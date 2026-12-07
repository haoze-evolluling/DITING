use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::atomic::{AtomicU64, Ordering};
use std::sync::mpsc::{sync_channel, Receiver, SyncSender, TrySendError};
use std::sync::{Arc, Mutex};
use std::thread::JoinHandle;

#[derive(Debug, Clone, Default)]
pub struct CallbackStats {
    pub delivered: u64,
    pub dropped: u64,
    pub panics: u64,
    pub thread: String,
}

pub struct Dispatcher {
    name: String,
    tx: Mutex<Option<SyncSender<String>>>,
    join: Mutex<Option<JoinHandle<()>>>,
    delivered: Arc<AtomicU64>,
    dropped: Arc<AtomicU64>,
    panics: Arc<AtomicU64>,
}

impl Dispatcher {
    pub fn spawn<F>(
        name: &str,
        capacity: usize,
        factory: impl FnOnce() -> F + Send + 'static,
    ) -> Result<Arc<Dispatcher>, String>
    where
        F: FnMut(&str) + Send + 'static,
    {
        let (tx, rx) = sync_channel::<String>(capacity.max(1));
        let delivered = Arc::new(AtomicU64::new(0));
        let dropped = Arc::new(AtomicU64::new(0));
        let panics = Arc::new(AtomicU64::new(0));
        let counters = (delivered.clone(), panics.clone());

        let join = std::thread::Builder::new()
            .name(name.to_string())
            .spawn(move || run(&rx, factory, counters))
            .map_err(|err| format!("spawn the callback thread '{name}': {err}"))?;

        Ok(Arc::new(Dispatcher {
            name: name.to_string(),
            tx: Mutex::new(Some(tx)),
            join: Mutex::new(Some(join)),
            delivered,
            dropped,
            panics,
        }))
    }

    pub fn dispatch(&self, payload: String) -> bool {
        let sender = self
            .tx
            .lock()
            .unwrap_or_else(|err| err.into_inner())
            .clone();
        let Some(sender) = sender else {
            self.dropped.fetch_add(1, Ordering::SeqCst);
            return false;
        };
        match sender.try_send(payload) {
            Ok(()) => true,
            Err(TrySendError::Full(_)) => {
                self.dropped.fetch_add(1, Ordering::SeqCst);
                false
            }
            Err(TrySendError::Disconnected(_)) => {
                self.dropped.fetch_add(1, Ordering::SeqCst);
                false
            }
        }
    }

    pub fn stop(&self) {
        self.tx.lock().unwrap_or_else(|err| err.into_inner()).take();
        let handle = self
            .join
            .lock()
            .unwrap_or_else(|err| err.into_inner())
            .take();
        if let Some(handle) = handle {
            let _ = handle.join();
        }
    }

    pub fn stats(&self) -> CallbackStats {
        CallbackStats {
            delivered: self.delivered.load(Ordering::SeqCst),
            dropped: self.dropped.load(Ordering::SeqCst),
            panics: self.panics.load(Ordering::SeqCst),
            thread: self.name.clone(),
        }
    }
}

impl Drop for Dispatcher {
    fn drop(&mut self) {
        self.stop();
    }
}

fn run<F>(
    queue: &Receiver<String>,
    factory: impl FnOnce() -> F,
    counters: (Arc<AtomicU64>, Arc<AtomicU64>),
) where
    F: FnMut(&str),
{
    let (delivered, panics) = counters;
    let mut handler = factory();
    while let Ok(payload) = queue.recv() {
        match catch_unwind(AssertUnwindSafe(|| handler(&payload))) {
            Ok(()) => {
                delivered.fetch_add(1, Ordering::SeqCst);
            }
            Err(_) => {
                panics.fetch_add(1, Ordering::SeqCst);
            }
        }
    }
}
