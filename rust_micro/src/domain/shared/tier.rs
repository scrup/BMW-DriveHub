// src/domain/shared/tier.rs
use serde::{Deserialize, Serialize};

#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Serialize, Deserialize)]
#[serde(rename_all = "SCREAMING_SNAKE_CASE")]
pub enum Tier {
    Bronze,
    Silver,
    Gold,
    Platinum,
}

impl Tier {
    pub fn from_db(s: &str) -> Option<Self> {
        match s {
            "BRONZE"   => Some(Self::Bronze),
            "ARGENT"   => Some(Self::Silver),
            "OR"       => Some(Self::Gold),
            "PLATINE"  => Some(Self::Platinum),
            _ => None,
        }
    }
}