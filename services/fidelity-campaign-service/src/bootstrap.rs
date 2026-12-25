//! Wires adapters and application services together, then runs the HTTP server.

use crate::{adapters, config::Config};

pub async fn run(config: Config) -> Result<(), Box<dyn std::error::Error>> {
    let pool = adapters::postgres::connect(&config).await?;
    sqlx::migrate!("./migrations").run(&pool).await?;
    tracing::info!("database connected and migrations applied");

    // src/bootstrap.rs — inside your existing startup
    let router = crate::adapters::http::build_router(pool.clone());
    let app = adapters::http::build_router(pool);
    let listener = tokio::net::TcpListener::bind(&config.bind_address).await?;
    tracing::info!(address = %config.bind_address, "service listening");
    axum::serve(listener, app).await?;
    Ok(())
}
