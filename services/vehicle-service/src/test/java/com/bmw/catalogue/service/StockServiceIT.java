package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.request.CreateExemplaireRequest;
import com.bmw.catalogue.dto.request.UpdateExemplaireRequest;
import com.bmw.catalogue.dto.request.UpdateStatutVehiculeRequest;
import com.bmw.catalogue.dto.request.UpdateStockThresholdRequest;
import com.bmw.catalogue.dto.response.StockResponse;
import com.bmw.catalogue.entity.*;
import com.bmw.catalogue.enums.Carburant;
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
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static com.bmw.catalogue.enums.StatutVehicule.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=${CATALOGUE_TEST_URL}",
        "spring.datasource.username=${CATALOGUE_TEST_USER}",
        "spring.datasource.password=${CATALOGUE_TEST_PASSWORD}"
})
@ActiveProfiles("dev")
class StockServiceIT {
    private static final String VIN = "WBA12345678901234";
    private static final String SECOND = "WBA12345678901235";
    private static final Sort DEFAULT = Sort.unsorted();
    @Autowired StockService stocks;
    @Autowired ExemplaireVehiculeService vehicles;
    @Autowired EntityManager em;
    @Autowired TransactionTemplate transactions;
    private UUID categoryId;
    private UUID modelId;
    private UUID dealerId;

    private void setup() {
        var category = new Categorie("Stock-" + UUID.randomUUID());
        var model = new ModeleVehicule(category, "X5", "V6", Carburant.ESSENCE,
                300, BigDecimal.valueOf(65000), 2025);
        var dealer = new Concession("Centre", "Rue", "Tunis", "111");
        em.persist(category);
        em.persist(model);
        em.persist(dealer);
        em.flush();
        categoryId = category.getId();
        modelId = model.getId();
        dealerId = dealer.getId();
    }

    private UUID add(String vin) {
        return vehicles.create(new CreateExemplaireRequest(modelId, dealerId, vin, "Bleu", 0)).id();
    }

    private StockResponse current() {
        var page = stocks.listByDealership(dealerId, 1, 5, DEFAULT);
        assertThat(page.total()).isOne();
        return page.items().getFirst();
    }

    @Test
    @Transactional
    void tracksReservationsMaintenanceSalesAndRetirement() {
        setup();
        UUID first = add(VIN);
        UUID second = add(SECOND);
        em.clear();
        assertThat(current().stockQuantity()).isEqualTo(2);
        vehicles.update(first, new UpdateExemplaireRequest(VIN, "Gris", 3));
        assertThat(current().stockQuantity()).isEqualTo(2);
        vehicles.updateStatus(first, new UpdateStatutVehiculeRequest(RESERVE));
        assertThat(current().stockQuantity()).isOne();
        vehicles.updateStatus(first, new UpdateStatutVehiculeRequest(DISPONIBLE));
        assertThat(current().stockQuantity()).isEqualTo(2);
        vehicles.updateStatus(first, new UpdateStatutVehiculeRequest(EN_MAINTENANCE));
        assertThat(current().stockQuantity()).isOne();
        vehicles.updateStatus(first, new UpdateStatutVehiculeRequest(DISPONIBLE));
        vehicles.updateStatus(first, new UpdateStatutVehiculeRequest(RETIRE));
        vehicles.updateStatus(second, new UpdateStatutVehiculeRequest(VENDU));
        vehicles.updateStatus(second, new UpdateStatutVehiculeRequest(LIVRE));
        em.clear();
        assertThat(current().stockQuantity()).isZero();
        assertThat(current().lowStock()).isTrue();
    }

    @Test
    @Transactional
    void thresholdEqualityAndRecountPreserveSettings() {
        setup();
        add(VIN);
        UUID id = current().id();
        assertThat(stocks.listLowStocks(1, 5, DEFAULT).items()).isEmpty();
        var threshold = stocks.updateThreshold(id, new UpdateStockThresholdRequest(1));
        assertThat(threshold.lowStock()).isTrue();
        assertThat(stocks.listLowStocks(1, 5, Sort.by("stockQuantity")).items()).containsExactly(threshold);
        em.find(Stock.class, id).setQuantiteDisponible(42);
        em.flush();
        em.clear();
        stocks.synchronize(modelId, dealerId);
        assertThat(stocks.synchronize(modelId, dealerId).stockQuantity()).isOne();
        add(SECOND);
        var updated = stocks.getById(id);
        assertThat(updated.alertThreshold()).isOne();
        assertThat(updated.lowStock()).isFalse();
        assertThat(updated.updatedAt()).isNotNull();
    }

    @Test
    @Transactional
    void isolatesDealersAndPaginates() {
        setup();
        add(VIN);
        var dealer = new Concession("B", "Rue", "Tunis", "222");
        em.persist(dealer);
        em.flush();
        var empty = stocks.synchronize(modelId, dealer.getId());
        assertThat(empty.stockQuantity()).isZero();
        assertThat(current().stockQuantity()).isOne();
        assertThat(stocks.listByModel(modelId, 1, 1, Sort.by("stockQuantity")).items()).containsExactly(empty);
        assertThat(stocks.list(1, 1, Sort.by("modelId")).totalPages()).isEqualTo(2);
        assertThat(stocks.listLowStocks(1, 5, DEFAULT).items()).containsExactly(empty);
    }

    @Test
    void rejectsNegativeThresholdAndMissingReferences() {
        UUID unknown = UUID.randomUUID();
        assertThatThrownBy(() -> stocks.updateThreshold(unknown, new UpdateStockThresholdRequest(-1)))
                .isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> stocks.synchronize(unknown, unknown)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> stocks.updateThreshold(unknown, new UpdateStockThresholdRequest(1)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> stocks.listByDealership(unknown, 1, 10, DEFAULT))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rollsBackStockAndVehicleTogether() {
        transactions.executeWithoutResult(tx -> {
            setup();
            add(VIN);
            assertThat(current().stockQuantity()).isOne();
            tx.setRollbackOnly();
        });
        assertThatThrownBy(() -> vehicles.getByVin(VIN)).isInstanceOf(ResourceNotFoundException.class);
        assertThat(stocks.list(1, 10, DEFAULT).items()).isEmpty();
    }

    @Autowired StockHoldService holds;

    @org.junit.jupiter.api.RepeatedTest(5)
    void concurrentHoldsAndReplays() throws Exception {
        transactions.executeWithoutResult(tx -> setup());
        UUID id = add(VIN);
        int callers = 8;
        try (var executor = Executors.newFixedThreadPool(callers)) {
            var start = new CyclicBarrier(callers);
            java.util.concurrent.Callable<UUID> reserve = () -> {
                var key = UUID.randomUUID();
                start.await(10, TimeUnit.SECONDS);
                try {
                    return holds.apply(key,id,StockHoldService.Action.HOLD).reservationId();
                } catch (com.bmw.catalogue.exception.BusinessConflictException conflict) {
                    return null;
                }
            };
            var requests = java.util.stream.IntStream.range(0,callers)
                    .mapToObj(i -> executor.submit(reserve)).toList();
            var winners = new java.util.ArrayList<UUID>();
            for (var request : requests) {
                var winner = request.get(20,TimeUnit.SECONDS);
                if (winner != null) winners.add(winner);
            }
            assertThat(winners).hasSize(1);
            var key = winners.getFirst();
            var retryStart = new CyclicBarrier(callers);
            var retries = java.util.stream.IntStream.range(0,callers).mapToObj(i -> executor.submit(() -> {
                retryStart.await(10,TimeUnit.SECONDS);
                return holds.apply(key,id,StockHoldService.Action.HOLD);
            })).toList();
            for (var retry : retries) {
                assertThat(retry.get(20,TimeUnit.SECONDS))
                    .isEqualTo(new StockHoldService.Receipt(key,id,"HELD"));
            }
            assertThat(holds.available(modelId,dealerId)).isEmpty();
            assertThat(current().stockQuantity()).isZero();
            for (int i=0; i<2; i++)
                assertThat(holds.apply(key,id,StockHoldService.Action.RELEASE).state()).isEqualTo("RELEASED");
            assertThat(current().stockQuantity()).isOne();
            // A simultaneous payment and cancellation must produce just one terminal receipt.
            var raceKey = UUID.randomUUID();
            holds.apply(raceKey,id,StockHoldService.Action.HOLD);
            var finish = new CyclicBarrier(2);
            var transitions = java.util.List.of(StockHoldService.Action.RELEASE,StockHoldService.Action.CONFIRM);
            var outcomes = transitions.stream().map(action -> executor.submit(() -> {
                finish.await(10,TimeUnit.SECONDS);
                try {
                    return holds.apply(raceKey,id,action);
                } catch (com.bmw.catalogue.exception.BusinessConflictException conflict) {
                    return null;
                }
            })).toList();
            var release = outcomes.get(0).get(20,TimeUnit.SECONDS);
            var confirm = outcomes.get(1).get(20,TimeUnit.SECONDS);
            assertThat(release == null).isNotEqualTo(confirm == null);
            if (confirm != null) {
                assertThat(confirm.state()).isEqualTo("CONFIRMED");
                assertThat(holds.apply(raceKey,id,StockHoldService.Action.CONFIRM)).isEqualTo(confirm);
                assertThatThrownBy(() -> holds.apply(raceKey,id,StockHoldService.Action.RELEASE))
                        .isInstanceOf(com.bmw.catalogue.exception.BusinessConflictException.class);
                assertThat(current().stockQuantity()).isZero();
                return;
            }
            assertThat(release.state()).isEqualTo("RELEASED");
            assertThat(holds.apply(raceKey,id,StockHoldService.Action.RELEASE)).isEqualTo(release);
            assertThat(current().stockQuantity()).isOne();
            var order = UUID.randomUUID();
            holds.apply(order,id,StockHoldService.Action.HOLD);
            for (int i=0; i<2; i++)
                assertThat(holds.apply(order,id,StockHoldService.Action.CONFIRM).state()).isEqualTo("CONFIRMED");
            assertThatThrownBy(() -> holds.apply(order,id,StockHoldService.Action.RELEASE))
                .isInstanceOf(com.bmw.catalogue.exception.BusinessConflictException.class);
            assertThat(current().stockQuantity()).isZero();
        } finally {
            transactions.executeWithoutResult(tx -> {
                em.createNativeQuery("delete from catalogue.stock_holds where instance_id=:id").setParameter("id",id).executeUpdate();
                em.createQuery("delete from Stock s where s.modele.id=:id").setParameter("id",modelId).executeUpdate();
                em.remove(em.find(ExemplaireVehicule.class,id));
                em.remove(em.find(ModeleVehicule.class,modelId));
                em.remove(em.find(Concession.class,dealerId));
                em.remove(em.find(Categorie.class,categoryId));
            });
        }
    }

    @Test
    void concurrentFirstInsertsShareOneStock() throws Exception {
        transactions.executeWithoutResult(tx -> setup());
        try (var executor = Executors.newFixedThreadPool(2)) {
            var start = new CyclicBarrier(2);
            var first = executor.submit(() -> { start.await(10, TimeUnit.SECONDS); return add(VIN); });
            var second = executor.submit(() -> { start.await(10, TimeUnit.SECONDS); return add(SECOND); });
            first.get(20, TimeUnit.SECONDS);
            second.get(20, TimeUnit.SECONDS);
            assertThat(current().stockQuantity()).isEqualTo(2);
        } finally {
            transactions.executeWithoutResult(tx -> {
                em.createQuery("delete from Stock s where s.modele.id = :id").setParameter("id", modelId).executeUpdate();
                em.createQuery("delete from ExemplaireVehicule e where e.modele.id = :id")
                        .setParameter("id", modelId).executeUpdate();
                em.remove(em.find(ModeleVehicule.class, modelId));
                em.remove(em.find(Concession.class, dealerId));
                em.remove(em.find(Categorie.class, categoryId));
            });
        }
    }
}
