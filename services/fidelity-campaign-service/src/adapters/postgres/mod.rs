//! SQLx pool, repository implementations, row mapping, and PostgreSQL transaction handling.
pub mod campaigns;
pub mod loyalty;
pub mod notifications;

use crate::config::Config;
use sqlx::{postgres::PgPoolOptions, PgPool};

/// Opens a PostgreSQL connection pool using the service configuration.
pub async fn connect(config: &Config) -> Result<PgPool, sqlx::Error> {
    PgPoolOptions::new()
        .max_connections(config.database_max_connections)
        .connect(&config.database_url)
        .await
}
