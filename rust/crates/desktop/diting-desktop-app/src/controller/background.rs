use std::path::{Path, PathBuf};
use std::time::UNIX_EPOCH;

use serde::{Deserialize, Serialize};

use diting_desktop_api::config::{LoginBgConfig, BACKGROUND_PRESET_KIND, BACKGROUND_PRESET_URL};

use crate::controller::ControllerError;
use crate::AppRuntime;

const VALID_EXTENSIONS: [&str; 4] = [".webp", ".png", ".jpg", ".jpeg"];
const MAX_IMAGE_BYTES: usize = 10 * 1024 * 1024;
const MAX_URL_LEN: usize = 2048;

/// 背景作用范围：登录页与主界面各自独立配置、独立存储图片文件。
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum BackgroundScope {
    Login,
    App,
}

impl BackgroundScope {
    /// 磁盘上的文件名前缀，两个范围互不覆盖。
    pub fn file_prefix(self) -> &'static str {
        match self {
            BackgroundScope::Login => "login_bg",
            BackgroundScope::App => "app_bg",
        }
    }

    /// 自定义图片的读取路径，同时作为前端提交「沿用已上传图片」时的识别标记。
    fn image_url(self) -> &'static str {
        match self {
            BackgroundScope::Login => "/api/v1/auth/background/image",
            BackgroundScope::App => "/api/v1/app/background/image",
        }
    }

    fn read(self, runtime: &AppRuntime) -> LoginBgConfig {
        match self {
            BackgroundScope::Login => runtime.config().web.background,
            BackgroundScope::App => runtime.config().web.app_background,
        }
    }

    fn write(self, runtime: &AppRuntime, config: LoginBgConfig) -> Result<(), String> {
        runtime.update_config(|current| match self {
            BackgroundScope::Login => current.web.background = config.clone(),
            BackgroundScope::App => current.web.app_background = config.clone(),
        })?;
        Ok(())
    }
}

#[derive(Debug, Clone, Default, Serialize, Deserialize)]
#[serde(rename_all = "camelCase")]
pub struct BackgroundResponse {
    #[serde(rename = "type")]
    pub kind: String,
    pub url: String,
    pub opacity: i32,
    pub blur: i32,
    pub updated_at: i64,
}

#[derive(Debug, Clone, Default)]
pub struct SetBackgroundInput {
    pub kind: String,
    pub url: String,
    pub opacity: i32,
    pub blur: i32,
    pub image: Option<Vec<u8>>,
}

pub struct BackgroundImage {
    pub data: Vec<u8>,
    pub content_type: String,
    pub modified_millis: i64,
}

fn storage_dir(runtime: &AppRuntime) -> PathBuf {
    runtime.background_dir().to_path_buf()
}

fn detect_image(data: &[u8]) -> Option<(&'static str, &'static str)> {
    if data.len() >= 8 && data.starts_with(b"\x89PNG\r\n\x1a\n") {
        return Some((".png", "image/png"));
    }
    if data.len() >= 3 && data[0] == 0xFF && data[1] == 0xD8 && data[2] == 0xFF {
        return Some((".jpg", "image/jpeg"));
    }
    if data.len() >= 12 && &data[0..4] == b"RIFF" && &data[8..12] == b"WEBP" {
        return Some((".webp", "image/webp"));
    }
    let probe = &data[..data.len().min(4096)];
    let text = String::from_utf8_lossy(probe).to_ascii_lowercase();
    if text.contains("<svg") || (text.contains("<?xml") && text.contains("svg")) {
        return Some((".svg", "image/svg+xml"));
    }
    None
}

fn find_existing(dir: &Path, prefix: &str) -> Option<PathBuf> {
    for ext in VALID_EXTENSIONS {
        let path = dir.join(format!("{prefix}{ext}"));
        if let Ok(metadata) = std::fs::metadata(&path) {
            if metadata.is_file() && metadata.len() > 0 {
                return Some(path);
            }
        }
    }
    None
}

/// 只清理当前范围前缀下的图片与临时文件，不影响另一个范围。
fn clean_existing(dir: &Path, prefix: &str) {
    let Ok(entries) = std::fs::read_dir(dir) else {
        return;
    };
    for entry in entries.flatten() {
        let name = entry.file_name().to_string_lossy().into_owned();
        if !name.starts_with(prefix) {
            continue;
        }
        let lower = name.to_ascii_lowercase();
        if VALID_EXTENSIONS.iter().any(|ext| lower.ends_with(ext)) || lower.ends_with(".tmp") {
            let _ = std::fs::remove_file(entry.path());
        }
    }
}

fn response(config: &LoginBgConfig, url: &str) -> BackgroundResponse {
    BackgroundResponse {
        kind: config.kind.clone(),
        url: url.to_string(),
        opacity: config.opacity,
        blur: config.blur,
        updated_at: config.updated_at,
    }
}

impl AppRuntime {
    /// 读取当前生效的背景配置；`custom` 但磁盘上图片已丢失时回退为无背景。
    pub fn background(&self, scope: BackgroundScope) -> BackgroundResponse {
        let config = scope.read(self);
        let dir = storage_dir(self);
        match config.kind.as_str() {
            BACKGROUND_PRESET_KIND => response(&config, BACKGROUND_PRESET_URL),
            "custom" => {
                if find_existing(&dir, scope.file_prefix()).is_none() {
                    return response(&config, "");
                }
                let url = format!("{}?t={}", scope.image_url(), config.updated_at);
                response(&config, &url)
            }
            "url" if !config.url.is_empty() => response(&config, &config.url),
            _ => response(&config, ""),
        }
    }

    pub fn set_background(
        &self,
        scope: BackgroundScope,
        input: SetBackgroundInput,
    ) -> Result<BackgroundResponse, ControllerError> {
        let opacity = input.opacity.clamp(0, 100);
        let blur = input.blur.clamp(0, 20);
        let dir = storage_dir(self);
        let prefix = scope.file_prefix();
        let updated_at = now_unix();

        if let Some(image) = input.image {
            if image.is_empty() {
                return Err(ControllerError::new("图片数据内容为空"));
            }
            if image.len() > MAX_IMAGE_BYTES {
                return Err(ControllerError::new("图片数据体积过大 (超过 10MB 限额)"));
            }
            let (ext, _) = detect_image(&image).ok_or_else(|| {
                ControllerError::new("图片文件头校验失败，仅支持 WebP、PNG、JPEG 与 SVG 格式")
            })?;
            std::fs::create_dir_all(&dir)
                .map_err(|error| ControllerError::new(format!("创建背景存储目录失败: {error}")))?;
            // clean_existing 会删除同前缀的临时文件，必须先清理再写入临时文件。
            clean_existing(&dir, prefix);
            let target = dir.join(format!("{prefix}{ext}"));
            let temporary = dir.join(format!("{prefix}_upload.tmp"));
            std::fs::write(&temporary, &image)
                .map_err(|error| ControllerError::new(format!("写入背景临时文件失败: {error}")))?;
            std::fs::rename(&temporary, &target).map_err(|error| {
                ControllerError::new(format!("持久化背景图片文件失败: {error}"))
            })?;

            scope
                .write(
                    self,
                    LoginBgConfig {
                        kind: "custom".to_string(),
                        url: scope.image_url().to_string(),
                        opacity,
                        blur,
                        updated_at,
                    },
                )
                .map_err(ControllerError::new)?;
            return Ok(self.background(scope));
        }

        let trimmed = input.url.trim().to_string();
        if input.kind == "custom" || trimmed.contains(scope.image_url()) {
            if find_existing(&dir, prefix).is_none() {
                return Err(ControllerError::new(
                    "服务端尚未存储自定义背景图片，请先上传本地图片",
                ));
            }
            scope
                .write(
                    self,
                    LoginBgConfig {
                        kind: "custom".to_string(),
                        url: scope.image_url().to_string(),
                        opacity,
                        blur,
                        updated_at,
                    },
                )
                .map_err(ControllerError::new)?;
            return Ok(self.background(scope));
        }

        if trimmed.starts_with("http://") || trimmed.starts_with("https://") {
            if trimmed.len() > MAX_URL_LEN {
                return Err(ControllerError::new("图片网络链接长度超过 2048 字符上限"));
            }
            clean_existing(&dir, prefix);
            scope
                .write(
                    self,
                    LoginBgConfig {
                        kind: "url".to_string(),
                        url: trimmed.clone(),
                        opacity,
                        blur,
                        updated_at,
                    },
                )
                .map_err(ControllerError::new)?;
            return Ok(self.background(scope));
        }

        // 其余情况（preset / none / 非法输入）按来源类型落库，图片文件不再需要。
        clean_existing(&dir, prefix);
        let kind = if input.kind == BACKGROUND_PRESET_KIND {
            BACKGROUND_PRESET_KIND
        } else {
            "none"
        };
        scope
            .write(
                self,
                LoginBgConfig {
                    kind: kind.to_string(),
                    url: if kind == BACKGROUND_PRESET_KIND {
                        BACKGROUND_PRESET_URL.to_string()
                    } else {
                        String::new()
                    },
                    opacity,
                    blur,
                    updated_at,
                },
            )
            .map_err(ControllerError::new)?;
        Ok(self.background(scope))
    }

    pub fn reset_background(
        &self,
        scope: BackgroundScope,
    ) -> Result<BackgroundResponse, ControllerError> {
        clean_existing(&storage_dir(self), scope.file_prefix());
        scope
            .write(
                self,
                LoginBgConfig {
                    kind: "none".to_string(),
                    url: String::new(),
                    opacity: 40,
                    blur: 0,
                    updated_at: now_unix(),
                },
            )
            .map_err(ControllerError::new)?;
        Ok(self.background(scope))
    }

    pub fn background_image(&self, scope: BackgroundScope) -> Option<BackgroundImage> {
        let dir = storage_dir(self);
        let path = find_existing(&dir, scope.file_prefix())?;
        let data = std::fs::read(&path).ok()?;
        let metadata = std::fs::metadata(&path).ok()?;
        let modified_millis = metadata
            .modified()
            .ok()
            .and_then(|time| time.duration_since(UNIX_EPOCH).ok())
            .map(|duration| duration.as_millis() as i64)
            .unwrap_or(0);
        let ext = path
            .extension()
            .map(|ext| format!(".{}", ext.to_string_lossy().to_ascii_lowercase()))
            .unwrap_or_default();
        let content_type = match ext.as_str() {
            ".png" => "image/png",
            ".jpg" | ".jpeg" => "image/jpeg",
            ".svg" => "image/svg+xml",
            _ => "image/webp",
        };
        Some(BackgroundImage {
            data,
            content_type: content_type.to_string(),
            modified_millis,
        })
    }
}

fn now_unix() -> i64 {
    std::time::SystemTime::now()
        .duration_since(UNIX_EPOCH)
        .map(|duration| duration.as_secs() as i64)
        .unwrap_or(0)
}
