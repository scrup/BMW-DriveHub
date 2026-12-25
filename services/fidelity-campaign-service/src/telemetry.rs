//! Initializes tracing/log output; add metrics and distributed tracing exporters here.

pub fn init() {
    tracing_subscriber::fmt()
        .with_env_filter(tracing_subscriber::EnvFilter::from_default_env())
        .init();
}
