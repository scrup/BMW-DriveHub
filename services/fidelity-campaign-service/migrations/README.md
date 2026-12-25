<!-- Migration directory: versioned PostgreSQL schema changes for SQLx. -->

Add timestamped `.sql` migration files here as the domain schema is designed. Startup applies
pending migrations through SQLx after opening the PostgreSQL connection pool.
