use std::io;
use std::pin::Pin;
use std::task::{Context, Poll};

use async_compression::tokio::bufread::{DeflateDecoder, GzipDecoder, ZlibDecoder};
use bytes::Bytes;
use diting_cosmetic_core::inject::Upstream;
use diting_cosmetic_core::Injector;
use futures_util::StreamExt;
use http::header::{HeaderMap, ACCEPT_ENCODING, CONTENT_ENCODING};
use http::Response;
use http_body_util::{BodyExt, StreamBody};
use hyper::body::{Frame, Incoming};
use tokio::io::{AsyncBufReadExt, AsyncRead, BufReader, ReadBuf};
use tokio_util::io::{ReaderStream, StreamReader};

use crate::{BoxError, ResponseBody};

pub const READ_CHUNK: usize = 16 * 1024;

pub fn request_accepts_html(accept: &str) -> bool {
    accept.to_ascii_lowercase().contains("text/html")
}

pub fn is_html(content_type: &str) -> bool {
    content_type.to_ascii_lowercase().contains("text/html")
}

pub fn strip_accept_encoding(headers: &mut HeaderMap) {
    let accepts_html = headers
        .get(http::header::ACCEPT)
        .and_then(|value| value.to_str().ok())
        .is_some_and(request_accepts_html);
    if accepts_html {
        headers.remove(ACCEPT_ENCODING);
    }
}

pub fn passthrough(upstream: Response<Incoming>) -> Response<ResponseBody> {
    let (parts, body) = upstream.into_parts();
    Response::from_parts(parts, passthrough_body(body))
}

fn passthrough_body(body: Incoming) -> ResponseBody {
    body.map_err(|err| -> BoxError { Box::new(err) })
        .boxed_unsync()
}

pub async fn inject_html(upstream: Response<Incoming>, link: &str) -> Response<ResponseBody> {
    let (mut parts, body) = upstream.into_parts();
    let encoding = parts
        .headers
        .get(CONTENT_ENCODING)
        .and_then(|value| value.to_str().ok())
        .map(|value| value.trim().to_ascii_lowercase())
        .unwrap_or_default();

    if !matches!(encoding.as_str(), "" | "identity" | "gzip" | "deflate") {
        return Response::from_parts(parts, passthrough_body(body));
    }

    let reader: Box<dyn AsyncRead + Send + Unpin> = match encoding.as_str() {
        "gzip" => Box::new(GzipDecoder::new(BufReader::new(body_reader(body)))),
        "deflate" => {
            let mut buffered = BufReader::new(body_reader(body));
            let head = match buffered.fill_buf().await {
                Ok(head) => head.to_vec(),
                Err(_) => Vec::new(),
            };
            if is_zlib_stream(&head) {
                Box::new(ZlibDecoder::new(buffered))
            } else {
                Box::new(DeflateDecoder::new(buffered))
            }
        }
        _ => Box::new(body_reader(body)),
    };

    parts.headers.remove(http::header::CONTENT_LENGTH);
    parts.headers.remove(CONTENT_ENCODING);
    parts.headers.remove(http::header::TRANSFER_ENCODING);
    parts.headers.remove("content-security-policy");
    parts.headers.remove("content-security-policy-report-only");

    let reader = InjectingReader::new(reader, Injector::new(link.as_bytes().to_vec()));
    let stream = ReaderStream::new(reader).map(|item| {
        item.map(Frame::data)
            .map_err(|err| -> BoxError { Box::new(err) })
    });
    Response::from_parts(parts, StreamBody::new(stream).boxed_unsync())
}

fn body_reader(
    body: Incoming,
) -> StreamReader<impl futures_util::Stream<Item = io::Result<Bytes>>, Bytes> {
    let stream = BodyExt::into_data_stream(body).map(|item| item.map_err(io::Error::other));
    StreamReader::new(stream)
}

pub fn is_zlib_stream(head: &[u8]) -> bool {
    if head.len() < 2 {
        return false;
    }
    let cmf = head[0];
    let flg = head[1];
    (cmf & 0x0f) == 8 && (cmf >> 4) <= 7 && (u16::from(cmf) * 256 + u16::from(flg)) % 31 == 0
}

pub struct InjectingReader<R> {
    inner: R,
    injector: Injector,
    pending: Vec<u8>,
    pending_at: usize,
    scratch: Vec<u8>,
    done: bool,
}

impl<R> InjectingReader<R> {
    pub fn new(inner: R, injector: Injector) -> InjectingReader<R> {
        InjectingReader {
            inner,
            injector,
            pending: Vec::new(),
            pending_at: 0,
            scratch: vec![0; READ_CHUNK],
            done: false,
        }
    }

    pub fn injected(&self) -> bool {
        self.injector.injected()
    }

    fn take_injector_pending(&mut self) {
        let want = self.injector.pending_len();
        self.pending.resize(want, 0);
        let written = self.injector.pending_into(&mut self.pending);
        self.pending.truncate(written);
        self.pending_at = 0;
    }

    fn flush_pending(&mut self, buf: &mut ReadBuf<'_>) -> bool {
        let rest = &self.pending[self.pending_at..];
        if rest.is_empty() {
            return false;
        }
        let take = rest.len().min(buf.remaining());
        buf.put_slice(&rest[..take]);
        self.pending_at += take;
        if self.pending_at == self.pending.len() {
            self.pending.clear();
            self.pending_at = 0;
        }
        true
    }
}

impl<R: AsyncRead + Unpin> AsyncRead for InjectingReader<R> {
    fn poll_read(
        self: Pin<&mut Self>,
        cx: &mut Context<'_>,
        buf: &mut ReadBuf<'_>,
    ) -> Poll<io::Result<()>> {
        let this = self.get_mut();
        loop {
            if this.flush_pending(buf) {
                return Poll::Ready(Ok(()));
            }
            if this.injector.pending_len() > 0 {
                this.take_injector_pending();
                continue;
            }
            if this.done {
                return Poll::Ready(Ok(()));
            }

            this.scratch.resize(READ_CHUNK, 0);
            let mut chunk = ReadBuf::new(&mut this.scratch);
            let read = Pin::new(&mut this.inner).poll_read(cx, &mut chunk);
            let n = match read {
                Poll::Pending => return Poll::Pending,
                Poll::Ready(Err(err)) => return Poll::Ready(Err(err)),
                Poll::Ready(Ok(())) => chunk.filled().len(),
            };

            let upstream = if n == 0 {
                Upstream::EOF
            } else {
                Upstream::NONE
            };
            let outcome = this.injector.process(&mut this.scratch, n, upstream);
            let produced = outcome.out_len.min(this.scratch.len());
            this.pending.clear();
            this.pending_at = 0;
            this.pending.extend_from_slice(&this.scratch[..produced]);
            if n == 0 && this.pending.is_empty() && this.injector.pending_len() == 0 {
                this.done = true;
            }
        }
    }
}
