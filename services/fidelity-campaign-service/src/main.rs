//! Service entry point: initializes runtime concerns and starts the HTTP server.

mod application;
mod adapters;
mod bootstrap;
mod config;
mod domain;
mod ports;
mod telemetry;

#[tokio::main]
async fn main() -> Result<(), Box<dyn std::error::Error>> {
    // Loads local .env values when present; production can inject environment variables directly.
    let _ = dotenvy::dotenv();
    telemetry::init();
    bootstrap::run(config::Config::from_env()?).await
}
