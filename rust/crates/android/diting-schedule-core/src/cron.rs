use crate::civil::{self, Civil, MINUTE_MS};

const MAX_SEARCH_MINUTES: i64 = 366 * 24 * 60 * 5;

// Compute minute boundaries in i128 so inputs near the i64 edges cannot
// overflow; a boundary that does not fit in i64 has no representable answer.
fn first_minute_after(ms: i64) -> Option<i64> {
    let floor = (ms as i128).div_euclid(MINUTE_MS as i128) * MINUTE_MS as i128;
    i64::try_from(floor + MINUTE_MS as i128).ok()
}

fn minute_at_or_before(ms: i64) -> Option<i64> {
    let floor = (ms as i128).div_euclid(MINUTE_MS as i128) * MINUTE_MS as i128;
    i64::try_from(floor).ok()
}

#[derive(Debug, Clone)]
pub struct Cron {
    minutes: Vec<bool>,
    hours: Vec<bool>,
    days_of_month: Vec<bool>,
    months: Vec<bool>,
    days_of_week: Vec<bool>,
}

fn parse_field(expr: &str, low: i64, high: i64) -> Result<Vec<bool>, &'static str> {
    if expr.is_empty() {
        return Err("empty field");
    }
    let mut set = vec![false; (high + 1) as usize];
    for part in expr.split(',') {
        if part.is_empty() {
            return Err("empty list item");
        }
        let (range, step) = match part.split_once('/') {
            Some((range, step)) => {
                let step = step.parse::<i64>().map_err(|_| "bad step")?;
                (range, step)
            }
            None => (part, 1),
        };
        if step <= 0 {
            return Err("bad step");
        }
        let (start, end) = if range == "*" {
            (low, high)
        } else if let Some((a, b)) = range.split_once('-') {
            let a = a.parse::<i64>().map_err(|_| "bad number")?;
            let b = b.parse::<i64>().map_err(|_| "bad number")?;
            (a, b)
        } else {
            let value = range.parse::<i64>().map_err(|_| "bad number")?;
            (value, value)
        };
        if start < low || end > high || start > end {
            return Err("out of range");
        }
        let mut value = start;
        while value <= end {
            set[value as usize] = true;
            // A step near i64::MAX overflows past every valid bound (end <= 31),
            // so stop instead of wrapping to a negative index.
            value = match value.checked_add(step) {
                Some(next) => next,
                None => break,
            };
        }
    }
    Ok(set)
}

impl Cron {
    pub fn parse(expr: &str) -> Result<Cron, &'static str> {
        let fields: Vec<&str> = expr.split_whitespace().collect();
        if fields.len() != 5 {
            return Err("expected 5 fields");
        }
        let minutes = parse_field(fields[0], 0, 59)?;
        let hours = parse_field(fields[1], 0, 23)?;
        let days_of_month = parse_field(fields[2], 1, 31)?;
        let months = parse_field(fields[3], 1, 12)?;
        let raw_dow = parse_field(fields[4], 0, 7)?;
        let mut days_of_week = vec![false; 7];
        for (index, matched) in raw_dow.iter().enumerate().take(7) {
            days_of_week[index] = *matched;
        }
        if raw_dow[7] {
            days_of_week[0] = true;
        }
        Ok(Cron {
            minutes,
            hours,
            days_of_month,
            months,
            days_of_week,
        })
    }

    pub fn matches(&self, civil: &Civil) -> bool {
        self.minutes[civil.minute as usize]
            && self.hours[civil.hour as usize]
            && self.days_of_month[civil.day as usize]
            && self.months[civil.month as usize]
            && self.days_of_week[civil.weekday as usize]
    }

    pub fn next_after(&self, from_ms: i64) -> Option<i64> {
        let mut moment = first_minute_after(from_ms)?;
        for _ in 0..MAX_SEARCH_MINUTES {
            if self.matches(&civil::split(moment)) {
                return Some(moment);
            }
            moment = moment.checked_add(MINUTE_MS)?;
        }
        None
    }

    pub fn latest_at_or_before(&self, now_ms: i64) -> Option<i64> {
        let mut moment = minute_at_or_before(now_ms)?;
        for _ in 0..MAX_SEARCH_MINUTES {
            if self.matches(&civil::split(moment)) {
                return Some(moment);
            }
            moment = moment.checked_sub(MINUTE_MS)?;
        }
        None
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn civil_at(year: i64, month: i64, day: i64, hour: i64, minute: i64) -> Civil {
        civil::split(civil::epoch_ms(
            civil::days_from_civil(year, month, day),
            hour * 60 + minute,
        ))
    }

    #[test]
    fn parses_ranges_steps_and_lists() {
        let cron = Cron::parse("*/15 9-17 * * 1-5").expect("valid");
        assert!(cron.matches(&civil_at(2024, 1, 1, 9, 0)));
        assert!(cron.matches(&civil_at(2024, 1, 1, 17, 45)));
        assert!(!cron.matches(&civil_at(2024, 1, 1, 17, 50)));
        assert!(!cron.matches(&civil_at(2024, 1, 1, 8, 0)));
        assert!(!cron.matches(&civil_at(2024, 1, 6, 9, 0)));

        let listy = Cron::parse("0,30 8,20 1,15 * *").expect("valid");
        assert!(listy.matches(&civil_at(2024, 3, 15, 20, 30)));
        assert!(!listy.matches(&civil_at(2024, 3, 14, 20, 30)));

        assert!(Cron::parse("0 0 * * 7")
            .unwrap()
            .matches(&civil_at(2024, 1, 7, 0, 0)));
        assert!(Cron::parse("0 0 * * 0")
            .unwrap()
            .matches(&civil_at(2024, 1, 7, 0, 0)));
    }

    #[test]
    fn rejects_malformed_expressions() {
        assert!(Cron::parse("* * * *").is_err());
        assert!(Cron::parse("60 * * * *").is_err());
        assert!(Cron::parse("* 24 * * *").is_err());
        assert!(Cron::parse("*/0 * * * *").is_err());
        assert!(Cron::parse("a * * * *").is_err());
    }

    #[test]
    fn next_and_latest_occurrences_cross_midnight_and_month() {
        let cron = Cron::parse("30 23 * * *").expect("valid");
        let from = civil::epoch_ms(civil::days_from_civil(2024, 1, 31), 23 * 60 + 45);
        let next = cron.next_after(from).expect("next");
        let civil_next = civil::split(next);
        assert_eq!(
            (
                civil_next.month,
                civil_next.day,
                civil_next.hour,
                civil_next.minute
            ),
            (2, 1, 23, 30)
        );
        let latest = cron.latest_at_or_before(from).expect("latest");
        assert_eq!(civil::split(latest).day, 31);
    }

    #[test]
    fn huge_steps_stop_at_the_end_instead_of_overflowing() {
        let cron = Cron::parse(&format!("1-59/{} * * * *", i64::MAX)).expect("valid");
        assert!(cron.matches(&civil_at(2024, 1, 1, 0, 1)));
        assert!(!cron.matches(&civil_at(2024, 1, 1, 0, 2)));
        assert!(!cron.matches(&civil_at(2024, 1, 1, 0, 59)));
    }

    #[test]
    fn extreme_timestamps_stay_on_the_minute_grid() {
        let every_minute = Cron::parse("* * * * *").expect("valid");

        assert_eq!(every_minute.next_after(i64::MAX), None);
        assert_eq!(every_minute.latest_at_or_before(i64::MIN), None);

        let last_minute = (i64::MAX / MINUTE_MS) * MINUTE_MS;
        assert_eq!(
            every_minute.next_after(last_minute - MINUTE_MS),
            Some(last_minute)
        );
        assert_eq!(
            every_minute.latest_at_or_before(last_minute),
            Some(last_minute)
        );

        let first_minute = i64::MIN + (MINUTE_MS - i64::MIN.rem_euclid(MINUTE_MS));
        assert_eq!(every_minute.next_after(i64::MIN), Some(first_minute));
        assert_eq!(
            every_minute.latest_at_or_before(first_minute),
            Some(first_minute)
        );
        assert_eq!(every_minute.latest_at_or_before(first_minute - 1), None);
    }
}
