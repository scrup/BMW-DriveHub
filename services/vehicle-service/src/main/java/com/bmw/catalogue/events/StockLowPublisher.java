package com.bmw.catalogue.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@Profile("dev")
@EnableScheduling
@ConditionalOnProperty(name="vehicle.stock.publish", havingValue="true")
public class StockLowPublisher {
    private static final Logger LOG = LoggerFactory.getLogger(StockLowPublisher.class);
    private static final String KEY = "vehicle.stock.low";
    private final JdbcTemplate db;
    private final TransactionTemplate tx;
    private final RabbitTemplate rabbit;
    private final ObjectMapper mapper;

    record Data(UUID modelId, UUID dealershipId, int quantity) {}
    record Event(UUID eventId, String eventType, int schemaVersion, String occurredAt,
                 UUID correlationId, String producer, Data data) {}

    public StockLowPublisher(JdbcTemplate db, TransactionTemplate tx, RabbitTemplate rabbit, ObjectMapper mapper) {
        this.db = db;
        this.tx = tx;
        this.rabbit = rabbit;
        this.mapper = mapper;
    }

    // Validate the dedicated account without declaring topology or emitting a synthetic alert.
    @org.springframework.context.event.EventListener(org.springframework.boot.context.event.ApplicationReadyEvent.class)
    public void connect() {
        try {
            rabbit.execute(channel -> channel.isOpen());
            LOG.info("Vehicle stock publisher connected to RabbitMQ");
        } catch (org.springframework.amqp.AmqpException unavailable) {
            LOG.warn("RabbitMQ unavailable at startup. Stock alerts will stay in the outbox.");
        }
    }

    @Scheduled(fixedDelayString="${vehicle.stock.poll-ms:2000}",initialDelayString="${vehicle.stock.initial-ms:2000}")
    public void drain() {
        for (int i=0; i<20; i++) {
            if (!Boolean.TRUE.equals(tx.execute(status -> publishOne()))) break;
        }
    }

    private boolean publishOne() {
        var rows = db.query("""
                SELECT event_id,occurred_at,model_id,dealership_id,quantity
                FROM catalogue.stock_low_outbox
                WHERE published_at IS NULL AND next_attempt <= now()
                ORDER BY next_attempt,event_id LIMIT 1 FOR UPDATE SKIP LOCKED
                """, (rs,i) -> {
            UUID id = rs.getObject(1,UUID.class);
            Instant time = rs.getTimestamp(2).toInstant();
            return new Event(id,KEY,1,time.toString(),id,"vehicle-catalogue-service",
                    new Data(rs.getObject(3,UUID.class),rs.getObject(4,UUID.class),rs.getInt(5)));
        });
        if (rows.isEmpty()) return false;
        Event event = rows.getFirst();
        try {
            var message = MessageBuilder.withBody(mapper.writeValueAsBytes(event))
                    .setContentType("application/json").setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                    .setMessageId(event.eventId().toString()).setCorrelationId(event.correlationId().toString())
                    .setType(KEY).build();
            var confirmation = new CorrelationData();
            rabbit.send("bmw.events",KEY,message,confirmation);
            if (!confirmation.getFuture().get(4,TimeUnit.SECONDS).isAck() || confirmation.getReturned()!=null)
                throw new IllegalStateException("Unconfirmed or unroutable event");
        } catch (Exception failure) {
            if (failure instanceof InterruptedException) Thread.currentThread().interrupt();
            db.update("""
                    UPDATE catalogue.stock_low_outbox
                    SET attempts=attempts+1,
                        next_attempt=CASE WHEN attempts < 9 THEN clock_timestamp() +
                            LEAST(300, 2 << attempts) * interval '1 second' END
                    WHERE event_id=?
                    """,event.eventId());
            LOG.warn("Stock alert {} pending after {}",event.eventId(),failure.getClass().getSimpleName());
            return false;
        }
        db.update("""
                UPDATE catalogue.stock_low_outbox SET published_at=clock_timestamp(),next_attempt=NULL
                WHERE event_id=?
                """,event.eventId());
        return true;
    }
}
