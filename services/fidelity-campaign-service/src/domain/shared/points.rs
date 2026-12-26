// src/domain/shared/points.rs
/// Points are a liability. 100 pts = 2% → 1 pt = 0.02 TND.
pub const POINTS_TO_TND: f64 = 0.02;

#[derive(Debug, Clone, Copy, PartialEq, Eq, PartialOrd, Ord)]
pub struct Points(pub i64);

impl Points {
    pub fn as_tnd(self) -> f64 { self.0 as f64 * POINTS_TO_TND }
    pub fn is_at_least(self, needed: Points) -> bool { self.0 >= needed.0 }
}
