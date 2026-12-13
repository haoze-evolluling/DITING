use std::collections::HashMap;
use std::panic::{catch_unwind, AssertUnwindSafe};
use std::sync::{Arc, Mutex, MutexGuard, PoisonError};

const FIRST_HANDLE: u64 = 1;

struct RegistryState<T> {
    next_handle: u64,
    objects: HashMap<u64, Arc<T>>,
}

impl<T> RegistryState<T> {
    fn allocate_handle(&mut self) -> u64 {
        loop {
            let handle = self.next_handle;
            self.next_handle = if handle == u64::MAX {
                FIRST_HANDLE
            } else {
                handle + 1
            };
            if !self.objects.contains_key(&handle) {
                return handle;
            }
        }
    }
}

/// Maps opaque `u64` handles to shared objects.
///
/// Handles are never zero and are not reused while an object with the same
/// handle is still registered. Unknown, forged, or already removed handles
/// resolve to `None` without dereferencing any pointer.
///
/// The registry recovers from mutex poisoning, so callers can keep using it
/// after an unrelated caller panics while holding the internal lock.
pub struct HandleRegistry<T> {
    state: Mutex<RegistryState<T>>,
}

impl<T> HandleRegistry<T> {
    #[must_use]
    pub fn new() -> Self {
        Self {
            state: Mutex::new(RegistryState {
                next_handle: FIRST_HANDLE,
                objects: HashMap::new(),
            }),
        }
    }

    /// Registers `object` and returns its opaque handle.
    #[must_use]
    pub fn insert(&self, object: T) -> u64 {
        let mut state = self.lock();
        let handle = state.allocate_handle();
        state.objects.insert(handle, Arc::new(object));
        handle
    }

    /// Returns shared ownership of the object registered for `handle`.
    #[must_use]
    pub fn get(&self, handle: u64) -> Option<Arc<T>> {
        self.lock().objects.get(&handle).map(Arc::clone)
    }

    /// Unregisters `handle` and returns shared ownership of its object.
    ///
    /// After this returns, `get` and `remove` with the same handle yield
    /// `None`. Returning the `Arc` lets the caller decide when the object is
    /// dropped, outside the registry lock.
    #[must_use]
    pub fn remove(&self, handle: u64) -> Option<Arc<T>> {
        self.lock().objects.remove(&handle)
    }

    #[must_use]
    pub fn len(&self) -> usize {
        self.lock().objects.len()
    }

    #[must_use]
    pub fn is_empty(&self) -> bool {
        self.lock().objects.is_empty()
    }

    fn lock(&self) -> MutexGuard<'_, RegistryState<T>> {
        self.state.lock().unwrap_or_else(PoisonError::into_inner)
    }
}

impl<T> Default for HandleRegistry<T> {
    fn default() -> Self {
        Self::new()
    }
}

/// Resolves `handle` and runs `run` on the registered object.
///
/// Handles that do not convert to a `u64` or are not registered resolve to
/// `None` without dereferencing any pointer.
#[must_use]
pub fn with_handle<T, R>(
    registry: &HandleRegistry<T>,
    handle: impl TryInto<u64>,
    run: impl FnOnce(&T) -> R,
) -> Option<R> {
    let object = registry.get(handle.try_into().ok()?)?;
    Some(run(&object))
}

/// Resolves a handle to a mutex-protected object and runs `run` on the locked
/// value.
///
/// Poisoned locks are recovered, so one panicking caller does not disable the
/// object for later calls.
#[must_use]
pub fn with_locked_handle<T, R>(
    registry: &HandleRegistry<Mutex<T>>,
    handle: impl TryInto<u64>,
    run: impl FnOnce(&mut T) -> R,
) -> Option<R> {
    let object = registry.get(handle.try_into().ok()?)?;
    let mut object = object.lock().unwrap_or_else(PoisonError::into_inner);
    Some(run(&mut object))
}

/// Unregisters `handle` and drops its object.
///
/// Handles that do not convert to a `u64` or are not registered are ignored.
/// A panicking destructor is contained so it cannot unwind across an FFI
/// boundary.
pub fn free_handle<T>(registry: &HandleRegistry<T>, handle: impl TryInto<u64>) {
    let Ok(handle) = handle.try_into() else {
        return;
    };
    let _ = catch_unwind(AssertUnwindSafe(|| drop(registry.remove(handle))));
}

#[cfg(test)]
mod tests {
    use std::collections::HashSet;
    use std::panic::{catch_unwind, AssertUnwindSafe};
    use std::sync::atomic::{AtomicUsize, Ordering};
    use std::sync::{Arc, Barrier, Mutex};
    use std::thread;

    use super::{free_handle, with_handle, with_locked_handle, HandleRegistry};

    #[test]
    fn insert_get_remove_roundtrip() {
        let registry = HandleRegistry::new();
        let handle = registry.insert(String::from("payload"));
        assert_ne!(handle, 0);

        let first = registry.get(handle).expect("registered handle resolves");
        let second = registry
            .get(handle)
            .expect("registered handle resolves twice");
        assert!(Arc::ptr_eq(&first, &second));
        assert_eq!(first.as_str(), "payload");
        assert_eq!(registry.len(), 1);
        assert!(!registry.is_empty());

        let removed = registry.remove(handle).expect("registered handle removes");
        assert_eq!(removed.as_str(), "payload");
        assert!(registry.get(handle).is_none());
        assert!(registry.remove(handle).is_none());
        assert!(registry.is_empty());
    }

    #[test]
    fn shared_ownership_keeps_object_alive() {
        struct Tracked(Arc<AtomicUsize>);

        impl Drop for Tracked {
            fn drop(&mut self) {
                self.0.fetch_add(1, Ordering::SeqCst);
            }
        }

        let drops = Arc::new(AtomicUsize::new(0));
        let registry = HandleRegistry::new();
        let handle = registry.insert(Tracked(Arc::clone(&drops)));
        let held = registry.get(handle).expect("registered handle resolves");
        let removed = registry.remove(handle).expect("registered handle removes");

        drop(removed);
        assert_eq!(drops.load(Ordering::SeqCst), 0);
        drop(held);
        assert_eq!(drops.load(Ordering::SeqCst), 1);
    }

    #[test]
    fn stale_and_forged_handles_resolve_to_none() {
        let registry: HandleRegistry<u32> = HandleRegistry::new();
        for handle in [0, 1, 42, u64::MAX] {
            assert!(registry.get(handle).is_none());
            assert!(registry.remove(handle).is_none());
        }

        let handle = registry.insert(7);
        assert!(registry.remove(handle).is_some());
        assert!(registry.get(handle).is_none());
        assert!(registry.remove(handle).is_none());
    }

    #[test]
    fn helpers_resolve_signed_handles_and_release() {
        let registry = HandleRegistry::new();
        let handle = registry.insert(11_u32) as i64;

        assert_eq!(with_handle(&registry, handle, |value| *value), Some(11));
        assert!(with_handle(&registry, -1, |value| *value).is_none());

        free_handle(&registry, handle);
        assert!(with_handle(&registry, handle, |value| *value).is_none());
        assert!(registry.is_empty());
    }

    #[test]
    fn locked_helper_locks_and_recovers_poison() {
        let registry = HandleRegistry::new();
        let handle = registry.insert(Mutex::new(7_u32));

        let incremented = with_locked_handle(&registry, handle, |value| {
            *value += 1;
            *value
        });
        assert_eq!(incremented, Some(8));

        let poisoned = registry.get(handle).expect("registered handle resolves");
        let failed = catch_unwind(AssertUnwindSafe(|| {
            let _guard = poisoned.lock().expect("fresh lock");
            panic!("poison the object lock");
        }));
        assert!(failed.is_err());

        assert_eq!(
            with_locked_handle(&registry, handle, |value| *value),
            Some(8)
        );
    }

    #[test]
    fn handles_are_not_reused_after_removal() {
        let registry = HandleRegistry::new();
        let first = registry.insert("first");
        assert!(registry.remove(first).is_some());
        let second = registry.insert("second");
        assert_ne!(first, second);
    }

    #[test]
    fn concurrent_insert_get_remove() {
        const WRITERS: usize = 8;
        const OBSERVERS: usize = 4;
        const PER_WRITER: usize = 250;
        const LATE_WRITERS: usize = 4;
        const LATE_PER_WRITER: usize = 50;

        let registry = Arc::new(HandleRegistry::new());
        let insert_barrier = Arc::new(Barrier::new(WRITERS + 1));

        let writers: Vec<_> = (0..WRITERS)
            .map(|writer| {
                let registry = Arc::clone(&registry);
                let barrier = Arc::clone(&insert_barrier);
                thread::spawn(move || {
                    barrier.wait();
                    (0..PER_WRITER)
                        .map(|item| (registry.insert((writer, item)), (writer, item)))
                        .collect::<Vec<_>>()
                })
            })
            .collect();

        insert_barrier.wait();

        let handles = Arc::new(
            writers
                .into_iter()
                .flat_map(|writer| writer.join().expect("writer thread survives"))
                .collect::<Vec<_>>(),
        );

        let total = WRITERS * PER_WRITER;
        let unique: HashSet<u64> = handles.iter().map(|(handle, _)| *handle).collect();
        assert_eq!(unique.len(), total);
        assert_eq!(registry.len(), total);

        let action_barrier = Arc::new(Barrier::new(OBSERVERS + WRITERS + LATE_WRITERS + 1));

        let observers: Vec<_> = (0..OBSERVERS)
            .map(|_| {
                let registry = Arc::clone(&registry);
                let handles = Arc::clone(&handles);
                let barrier = Arc::clone(&action_barrier);
                thread::spawn(move || {
                    barrier.wait();
                    for (handle, expected) in handles.iter() {
                        if let Some(object) = registry.get(*handle) {
                            assert_eq!(*object, *expected);
                        }
                    }
                })
            })
            .collect();

        let removers: Vec<_> = (0..WRITERS)
            .map(|remover| {
                let registry = Arc::clone(&registry);
                let handles = Arc::clone(&handles);
                let barrier = Arc::clone(&action_barrier);
                thread::spawn(move || {
                    barrier.wait();
                    for (index, (handle, expected)) in handles.iter().enumerate() {
                        if index % WRITERS == remover {
                            let object = registry.remove(*handle).expect("owned handle removes");
                            assert_eq!(*object, *expected);
                        }
                    }
                })
            })
            .collect();

        let late_writers: Vec<_> = (0..LATE_WRITERS)
            .map(|writer| {
                let registry = Arc::clone(&registry);
                let barrier = Arc::clone(&action_barrier);
                thread::spawn(move || {
                    barrier.wait();
                    (0..LATE_PER_WRITER)
                        .map(|item| {
                            let value = (WRITERS + writer, item);
                            (registry.insert(value), value)
                        })
                        .collect::<Vec<_>>()
                })
            })
            .collect();

        action_barrier.wait();

        for observer in observers {
            observer.join().expect("observer thread survives");
        }
        for remover in removers {
            remover.join().expect("remover thread survives");
        }
        let late_handles: Vec<_> = late_writers
            .into_iter()
            .flat_map(|writer| writer.join().expect("late writer thread survives"))
            .collect();

        for (handle, _) in handles.iter() {
            assert!(registry.get(*handle).is_none());
        }
        assert_eq!(registry.len(), LATE_WRITERS * LATE_PER_WRITER);
        for (handle, expected) in late_handles {
            assert_eq!(
                *registry.get(handle).expect("late handle resolves"),
                expected
            );
            assert!(registry.remove(handle).is_some());
        }
        assert_eq!(registry.len(), 0);
    }

    #[test]
    fn poisoned_registry_remains_usable() {
        let registry = Arc::new(HandleRegistry::new());
        let handle = registry.insert(5_u32);

        let poisoner = Arc::clone(&registry);
        let join_result = thread::spawn(move || {
            let _guard = poisoner.lock();
            panic!("poison the registry lock");
        })
        .join();
        assert!(join_result.is_err());

        assert_eq!(*registry.get(handle).expect("old handle still resolves"), 5);

        let inserted = registry.insert(9);
        assert_eq!(
            *registry.get(inserted).expect("insert after poison works"),
            9
        );
        assert_eq!(
            *registry.remove(handle).expect("remove after poison works"),
            5
        );
    }
}
