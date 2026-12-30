# RabbitMQ

Keep broker definitions and exchange documentation here. Event payload contracts are maintained in `contracts/events/`.

The proposed Maintenance payload is in `contracts/events/maintenance.completed.schema.json` and is marked `PENDING_TEAM_APPROVAL`. Maintenance publishing remains disabled by default. Confirm the field names/types, routing key, exchange durability, publisher-confirm behavior, dead-letter policy and consumer idempotency with the service owners before enabling `MAINTENANCE_EVENTS_ENABLED`.
