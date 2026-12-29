use chrono::{DateTime, Utc};
use serde::Serialize;
use uuid::Uuid;

fn canonical_tier(tier: &str) -> Option<&'static str> {
    match tier.trim().to_ascii_uppercase().as_str() {
        "BRONZE" => Some("BRONZE"),
        "ARGENT" | "SILVER" => Some("ARGENT"),
        "OR" | "GOLD" => Some("OR"),
        "PLATINE" | "PLATINUM" => Some("PLATINE"),
        _ => None,
    }
}

#[derive(Debug, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
pub struct Notification {
    pub id: Uuid,
    #[serde(rename = "type")]
    pub notification_type: String,
    pub campaign_id: Option<Uuid>,
    pub message: String,
    pub read_at: Option<DateTime<Utc>>,
    pub created_at: DateTime<Utc>,
}

pub fn campaign_targets_tier(target_segment: Option<&str>, tier: &str) -> bool {
    let Some(target_segment) = target_segment else {
        return true;
    };

    let targets: Vec<_> = target_segment
        .split(',')
        .map(str::trim)
        .filter(|target| !target.is_empty())
        .collect();

    if targets.is_empty() {
        return true;
    }

    let Some(tier) = canonical_tier(tier) else {
        return false;
    };

    targets
        .iter()
        .any(|target| canonical_tier(target) == Some(tier))
}

#[cfg(test)]
mod tests {
    use super::campaign_targets_tier;

    #[test]
    fn empty_campaign_segments_target_every_tier() {
        assert!(campaign_targets_tier(None, "BRONZE"));
        assert!(campaign_targets_tier(Some("  "), "PLATINE"));
    }

    #[test]
    fn selected_campaign_segments_match_exact_tiers() {
        assert!(campaign_targets_tier(Some("BRONZE, ARGENT"), "ARGENT"));
        assert!(campaign_targets_tier(Some("SILVER"), "ARGENT"));
        assert!(!campaign_targets_tier(Some("BRONZE, ARGENT"), "OR"));
        assert!(!campaign_targets_tier(Some("OR"), "PLATINE"));
    }
}
