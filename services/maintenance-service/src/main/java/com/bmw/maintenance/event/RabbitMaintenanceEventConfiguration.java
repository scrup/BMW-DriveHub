package com.bmw.maintenance.event;

import org.springframework.amqp.core.TopicExchange;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@ConditionalOnProperty(prefix = "maintenance.events", name = "enabled", havingValue = "true")
@EnableScheduling
public class RabbitMaintenanceEventConfiguration {

    @Bean
    TopicExchange maintenanceEventsExchange(
            org.springframework.core.env.Environment environment) {
        return new TopicExchange(
                environment.getProperty("maintenance.events.exchange", "bmw.events"),
                true,
                false);
    }
}
