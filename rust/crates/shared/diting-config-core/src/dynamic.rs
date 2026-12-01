pub const DEFAULT_REQUEST_THRESHOLD: i64 = 5;
pub const DEFAULT_WINDOW_SECONDS: i64 = 60;
pub const DEFAULT_NXDOMAIN_SECONDS: i64 = 300;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct DynamicBlock {
    pub enabled: bool,
    pub request_threshold: i64,
    pub window_seconds: i64,
    pub nxdomain_seconds: i64,
}

impl DynamicBlock {
    pub fn normalized(
        enabled: bool,
        request_threshold: i64,
        window_seconds: i64,
        nxdomain_seconds: i64,
    ) -> Self {
        Self {
            enabled,
            request_threshold: at_least_one(request_threshold, DEFAULT_REQUEST_THRESHOLD),
            window_seconds: at_least_one(window_seconds, DEFAULT_WINDOW_SECONDS),
            nxdomain_seconds: at_least_one(nxdomain_seconds, DEFAULT_NXDOMAIN_SECONDS),
        }
    }
}

fn at_least_one(value: i64, default: i64) -> i64 {
    if value < 1 {
        default
    } else {
        value
    }
}

#[cfg(test)]
mod tests;
