package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.request.CreateExemplaireRequest;
import com.bmw.catalogue.dto.request.CreateTransfertRequest;
import com.bmw.catalogue.dto.request.UpdateStatutVehiculeRequest;
import com.bmw.catalogue.dto.request.UpdateStockThresholdRequest;
import com.bmw.catalogue.entity.*;
import com.bmw.catalogue.enums.Carburant;
import com.bmw.catalogue.exception.BusinessConflictException;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.bmw.catalogue.enums.StatutTransfert.*;
import static com.bmw.catalogue.enums.StatutVehicule.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=${CATALOGUE_TEST_URL}",
        "spring.datasource.username=${CATALOGUE_TEST_USER}",
        "spring.datasource.password=${CATALOGUE_TEST_PASSWORD}"
})
@ActiveProfiles("dev")
class TransfertServiceIT {
    @Autowired TransfertService transfers;
    @Autowired ExemplaireVehiculeService vehicles;
    @Autowired StockService stocks;
    @Autowired EntityManager em;
    @Autowired TransactionTemplate transactions;

    private UUID categoryId, modelId, origin, destination, car;

    private void setup() {
        var category = new Categorie("Transfert-" + UUID.randomUUID());
        var model = new ModeleVehicule(category, "X5", "V6", Carburant.ESSENCE,
                300, BigDecimal.valueOf(65000), 2025);
        var a = new Concession("Centre", "Rue A", "Tunis", "111");
        var b = new Concession("Sud", "Rue B", "Sfax", "222");
        em.persist(category);
        em.persist(model);
        em.persist(a);
        em.persist(b);
        em.flush();
        categoryId = category.getId();
        modelId = model.getId();
        origin = a.getId();
        destination = b.getId();
        car = vehicles.create(new CreateExemplaireRequest(modelId, origin,
                "WBA12345678901234", "Bleu", 0)).id();
    }

    private UUID request() {
        return transfers.create(new CreateTransfertRequest(car, origin, destination)).id();
    }

    private int quantity(UUID site) {
        return stocks.listByDealership(site, 1, 10, Sort.unsorted()).items().getFirst().stockQuantity();
    }

    @Test
    @Transactional
    void roundTripPreservesHistoryAndCountsOnce() {
        setup();
        var destinationStock = stocks.synchronize(modelId, destination);
        stocks.updateThreshold(destinationStock.id(), new UpdateStockThresholdRequest(2));
        UUID id = request();
        em.clear();
        var created = transfers.getById(id);
        assertThat(created.status()).isEqualTo(DEMANDE);
        assertThat(created.requestedAt()).isNotNull();
        assertThat(created.shippedAt()).isNull();
        assertThat(vehicles.getById(car).status()).isEqualTo(EN_TRANSFERT);
        assertThat(vehicles.getById(car).dealershipId()).isEqualTo(origin);
        assertThat(quantity(origin)).isZero();
        assertThat(quantity(destination)).isZero();

        var shipped = transfers.ship(id);
        em.clear();
        assertThat(shipped.status()).isEqualTo(EXPEDIE);
        assertThat(shipped.shippedAt()).isAfterOrEqualTo(created.requestedAt());
        assertThat(vehicles.getById(car).dealershipId()).isNull();
        assertThat(quantity(origin)).isZero();
        assertThat(quantity(destination)).isZero();

        var received = transfers.receive(id);
        em.clear();
        assertThat(received.status()).isEqualTo(RECEPTIONNE);
        assertThat(received.receivedAt()).isAfterOrEqualTo(shipped.shippedAt());
        assertThat(vehicles.getById(car).dealershipId()).isEqualTo(destination);
        assertThat(vehicles.getById(car).status()).isEqualTo(DISPONIBLE);
        assertThat(quantity(origin)).isZero();
        assertThat(quantity(destination)).isOne();
        assertThat(stocks.getById(destinationStock.id()).alertThreshold()).isEqualTo(2);

        transfers.create(new CreateTransfertRequest(car, destination, origin));
        assertThat(transfers.list(null, 1, 10, Sort.unsorted()).total()).isEqualTo(2);
        assertThat(transfers.list(RECEPTIONNE, 1, 10, Sort.by("requestedAt")).total()).isOne();
    }

    @Test
    @Transactional
    void cancelRestoresOriginAndAllowsNewRequest() {
        setup();
        var cancelled = transfers.cancel(request());
        em.clear();
        assertThat(cancelled.status()).isEqualTo(ANNULE);
        assertThat(cancelled.shippedAt()).isNull();
        assertThat(cancelled.receivedAt()).isNull();
        assertThat(quantity(origin)).isOne();
        assertThat(vehicles.getById(car).status()).isEqualTo(DISPONIBLE);
        assertThat(vehicles.getById(car).dealershipId()).isEqualTo(origin);
        assertThat(request()).isNotEqualTo(cancelled.id());
    }

    @Test
    @Transactional
    void rejectsDuplicateRequest() {
        setup();
        request();
        assertThatThrownBy(this::request).isInstanceOf(BusinessConflictException.class)
                .extracting("code").isEqualTo("TRANSFER_IN_PROGRESS");
    }

    @Test
    @Transactional
    void rejectsIncorrectOrigin() {
        setup();
        assertThatThrownBy(() -> transfers.create(new CreateTransfertRequest(car, destination, origin)))
                .isInstanceOf(BusinessConflictException.class).extracting("code").isEqualTo("INVALID_TRANSFER_ORIGIN");
    }

    @Test
    @Transactional
    void rejectsReservedVehicle() {
        setup();
        vehicles.updateStatus(car, new UpdateStatutVehiculeRequest(RESERVE));
        assertThatThrownBy(this::request).isInstanceOf(BusinessConflictException.class)
                .extracting("code").isEqualTo("VEHICLE_UNAVAILABLE");
    }

    @Test
    void validatesInputAndMissingTransfer() {
        var id = UUID.randomUUID();
        assertThatThrownBy(() -> transfers.create(new CreateTransfertRequest(id, id, id)))
                .isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> transfers.ship(id)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @Transactional
    void rejectsReceptionBeforeShipment() {
        setup();
        UUID id = request();
        assertThatThrownBy(() -> transfers.receive(id)).isInstanceOf(BusinessConflictException.class);
    }

    @Test
    @Transactional
    void rejectsCancellationAfterShipment() {
        setup();
        UUID id = request();
        transfers.ship(id);
        assertThatThrownBy(() -> transfers.cancel(id)).isInstanceOf(BusinessConflictException.class);
    }

    @Test
    void rollbackRestoresInventoryAndConcurrentReceiptsCreditOnlyOnce() throws Exception {
        transactions.executeWithoutResult(tx -> setup());
        try (var pool = Executors.newFixedThreadPool(2)) {
            transactions.executeWithoutResult(tx -> {
                request();
                assertThat(quantity(origin)).isZero();
                tx.setRollbackOnly();
            });
            assertThat(quantity(origin)).isOne();
            assertThat(vehicles.getById(car).status()).isEqualTo(DISPONIBLE);
            UUID id = request();
            transfers.ship(id);
            var barrier = new CyclicBarrier(2);
            Callable<String> receive = () -> {
                barrier.await(10, TimeUnit.SECONDS);
                try {
                    return transfers.receive(id).status().name();
                } catch (BusinessConflictException ex) {
                    return ex.getCode();
                }
            };
            var first = pool.submit(receive);
            var second = pool.submit(receive);
            assertThat(java.util.List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("RECEPTIONNE", "INVALID_TRANSFER_STATUS");
            assertThat(quantity(destination)).isOne();
            assertThat(quantity(origin)).isZero();
            assertThat(vehicles.getById(car).dealershipId()).isEqualTo(destination);
        } finally {
            transactions.executeWithoutResult(tx -> {
                em.createQuery("delete from Transfert t where t.exemplaire.id = :id")
                        .setParameter("id", car).executeUpdate();
                em.createQuery("delete from Stock s where s.modele.id = :id")
                        .setParameter("id", modelId).executeUpdate();
                em.remove(em.find(ExemplaireVehicule.class, car));
                em.remove(em.find(ModeleVehicule.class, modelId));
                em.remove(em.find(Concession.class, origin));
                em.remove(em.find(Concession.class, destination));
                em.remove(em.find(Categorie.class, categoryId));
            });
        }
    }
}
