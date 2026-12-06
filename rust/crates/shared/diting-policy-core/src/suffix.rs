pub(crate) fn domain_suffixes(domain: &str) -> impl Iterator<Item = &str> {
    std::iter::successors(Some(domain), |current| {
        let dot = current.find('.')?;
        if dot + 1 >= current.len() {
            return None;
        }
        Some(&current[dot + 1..])
    })
    .skip(1)
}
