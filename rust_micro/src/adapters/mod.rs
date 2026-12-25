//! Infrastructure adapters implement ports and connect the app to external systems.

pub mod http;
pub mod postgres;
pub mod rabbitmq;
pub mod jobs;
