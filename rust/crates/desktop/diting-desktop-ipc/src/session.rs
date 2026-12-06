use crate::auth::SessionInfo;

pub trait SessionStore: Send + Sync {
    fn load(&self) -> Vec<SessionInfo>;
    fn insert(&self, session: &SessionInfo);
    fn remove(&self, token: &str);
    fn clear(&self);
    fn prune(&self, now_unix: i64);
}
