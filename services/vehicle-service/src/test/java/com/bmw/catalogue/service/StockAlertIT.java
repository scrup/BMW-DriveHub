package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.request.CreateExemplaireRequest;
import com.bmw.catalogue.dto.request.UpdateStockThresholdRequest;
import com.bmw.catalogue.entity.*;
import com.bmw.catalogue.enums.Carburant;
import static org.awaitility.Awaitility.await;
import java.time.Duration;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=${CATALOGUE_TEST_URL}",
        "spring.datasource.username=${CATALOGUE_TEST_USER}",
        "spring.datasource.password=${CATALOGUE_TEST_PASSWORD}",
        "spring.rabbitmq.virtual-host=${STOCK_TEST_VHOST}",
        "vehicle.stock.publish=true", "vehicle.stock.initial-ms=100", "vehicle.stock.poll-ms=250"
})
@ActiveProfiles("dev")
@EnabledIfEnvironmentVariable(named="STOCK_TEST_VHOST",matches="drivehub-test-[a-f0-9]{32}")
class StockAlertIT {
    @Autowired TransactionTemplate tx;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate db;
    @Autowired StockHoldService holds;
    @Autowired StockService stocks;
    @Autowired ExemplaireVehiculeService vehicles;

    @Test void reservationAndThresholdCrossings() {
        var category = new Categorie("Test alerts");
        var model = new ModeleVehicule(category,"X5","V6",Carburant.ESSENCE,300,BigDecimal.valueOf(65000),2025);
        var dealer = new Concession("Centre","Rue","Tunis","111");
        tx.executeWithoutResult(t -> {
            em.persist(category);
            em.persist(model);
            em.persist(dealer);
        });
        UUID car = vehicles.create(new CreateExemplaireRequest(model.getId(),dealer.getId(),
                "WBA12345678901234","Bleu",0)).id();
        UUID key = UUID.randomUUID();
        tx.executeWithoutResult(t -> {
            holds.apply(key,car,StockHoldService.Action.HOLD);
            t.setRollbackOnly();
        });
        assertThat(db.queryForObject("select count(*) from catalogue.stock_low_outbox",Integer.class)).isZero();
        holds.apply(key,car,StockHoldService.Action.HOLD);
        holds.apply(key,car,StockHoldService.Action.HOLD);
        var low = stocks.synchronize(model.getId(),dealer.getId());
        assertThat(low.stockQuantity()).isZero();
        assertThat(db.queryForObject("select count(*) from catalogue.stock_low_outbox",Integer.class)).isOne();
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
            assertThat(db.queryForObject("select count(*) from catalogue.stock_low_outbox where published_at is not null",
                    Integer.class)).isOne());
        holds.apply(key,car,StockHoldService.Action.RELEASE);
        stocks.updateThreshold(low.id(),new UpdateStockThresholdRequest(1));
        stocks.updateThreshold(low.id(),new UpdateStockThresholdRequest(2));
        await().atMost(Duration.ofSeconds(15)).untilAsserted(() ->
            assertThat(db.queryForList("select quantity from catalogue.stock_low_outbox where published_at is not null",
                Integer.class)).containsExactlyInAnyOrder(0,1));
    }
}
