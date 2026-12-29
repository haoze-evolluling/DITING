use std::collections::HashMap;

use serde_json::{json, Value};

fn text<'a>(source: &'a Value, key: &str) -> &'a str {
    source.get(key).and_then(Value::as_str).unwrap_or("")
}

fn severity(ip_type: &str) -> i32 {
    match ip_type {
        "hosting" => 3,
        "business" => 2,
        "mobile" => 1,
        _ => 0,
    }
}

pub fn summarize(ip: &str, sources: &[Value]) -> Value {
    let mut counts: HashMap<&str, i32> = HashMap::new();
    for source in sources {
        if text(source, "status") != "hit" {
            continue;
        }
        let ip_type = text(source, "ipType");
        if ip_type.is_empty() {
            continue;
        }
        *counts.entry(ip_type).or_insert(0) += 1;
    }

    let mut ip_type = "business";
    let mut best = (-1, -1);
    for (candidate, count) in &counts {
        let key = (*count, severity(candidate));
        if key > best {
            best = key;
            ip_type = candidate;
        }
    }

    let level = match ip_type {
        "hosting" => "risky",
        "mobile" => "good",
        _ => "normal",
    };
    let organization = sources
        .iter()
        .filter(|source| text(source, "status") == "hit")
        .map(|source| text(source, "organization"))
        .find(|value| !value.is_empty())
        .unwrap_or("");
    let asn = sources
        .iter()
        .filter(|source| text(source, "status") == "hit")
        .map(|source| text(source, "asn"))
        .find(|value| !value.is_empty())
        .unwrap_or("");

    json!({
        "ip": ip,
        "ipType": ip_type,
        "level": level,
        "organization": organization,
        "asn": asn,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn row(status: &str, ip_type: &str, organization: &str, asn: &str) -> Value {
        json!({
            "status": status,
            "ipType": ip_type,
            "organization": organization,
            "asn": asn,
        })
    }

    #[test]
    fn majority_type_wins() {
        let report = summarize(
            "1.2.3.4",
            &[
                row("hit", "hosting", "", "AS1"),
                row("hit", "hosting", "Google", ""),
                row("hit", "mobile", "", ""),
            ],
        );
        assert_eq!(report["ipType"], "hosting");
        assert_eq!(report["level"], "risky");
        assert_eq!(report["organization"], "Google");
        assert_eq!(report["asn"], "AS1");
    }

    #[test]
    fn ties_break_toward_the_more_severe_type() {
        let report = summarize(
            "1.2.3.4",
            &[row("hit", "mobile", "", ""), row("hit", "business", "", "")],
        );
        assert_eq!(report["ipType"], "business");
        assert_eq!(report["level"], "normal");
    }

    #[test]
    fn only_hits_count_and_missing_types_fall_back_to_business() {
        let report = summarize(
            "1.2.3.4",
            &[
                row("failed", "mobile", "ignored", "AS9"),
                row("hit", "", "", ""),
            ],
        );
        assert_eq!(report["ipType"], "business");
        assert_eq!(report["level"], "normal");
        assert_eq!(report["organization"], "");
        assert_eq!(report["asn"], "");
    }

    #[test]
    fn mobile_is_excellent() {
        let report = summarize("1.2.3.4", &[row("hit", "mobile", "", "")]);
        assert_eq!(report["level"], "good");
    }
}
