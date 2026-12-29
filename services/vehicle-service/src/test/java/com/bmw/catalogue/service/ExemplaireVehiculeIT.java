package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.request.CreateExemplaireRequest;
import com.bmw.catalogue.dto.request.UpdateExemplaireRequest;
import com.bmw.catalogue.dto.request.UpdateStatutVehiculeRequest;
import com.bmw.catalogue.dto.response.ExemplaireResponse;
import com.bmw.catalogue.entity.*;
import com.bmw.catalogue.enums.Carburant;
import com.bmw.catalogue.enums.StatutVehicule;
import com.bmw.catalogue.exception.BusinessConflictException;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static com.bmw.catalogue.enums.StatutVehicule.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=${CATALOGUE_TEST_URL}",
        "spring.datasource.username=${CATALOGUE_TEST_USER}",
        "spring.datasource.password=${CATALOGUE_TEST_PASSWORD}"
})
@ActiveProfiles("dev")
@Transactional
class ExemplaireVehiculeIT {
    private static final String VIN = "WBA12345678901234";
    private static final String SECOND = "WBA12345678901235";
    @Autowired ExemplaireVehiculeService service;
    @Autowired EntityManager em;
    private UUID modelId;
    private UUID dealerId;

    @BeforeEach
    void prepare() {
        var category = new Categorie("SUV");
        var model = new ModeleVehicule(category, "X5", "V6", Carburant.ESSENCE,
                300, BigDecimal.valueOf(65000), 2025);
        var dealer = new Concession("Centre", "Rue A", "Tunis", "111");
        em.persist(category);
        em.persist(model);
        em.persist(dealer);
        em.flush();
        modelId = model.getId();
        dealerId = dealer.getId();
        em.clear();
    }

    private ExemplaireResponse add(String vin) {
        return service.create(new CreateExemplaireRequest(modelId, dealerId, vin, " Bleu ", 10));
    }

    private ExemplaireResponse change(UUID id, StatutVehicule status) {
        return service.updateStatus(id, new UpdateStatutVehiculeRequest(status));
    }

    @Test
    void normalizesVinAndPreservesRelationsOnEdit() {
        var created = add(" wba12345678901234 ");
        assertThat(created.status()).isEqualTo(DISPONIBLE);
        assertThat(created.exteriorColor()).isEqualTo("Bleu");
        assertThat(service.getByVin(VIN)).isEqualTo(created);
        service.update(created.id(), new UpdateExemplaireRequest(VIN, "Gris", 30));
        service.update(created.id(), new UpdateExemplaireRequest(SECOND, "Noir", 40));
        em.clear();
        var result = service.getByVin(" wba12345678901235 ");
        assertThat(result).isEqualTo(service.getById(created.id()));
        assertThat(result.mileageKm()).isEqualTo(40);
        assertThat(result.modelId()).isEqualTo(modelId);
        assertThat(result.dealershipId()).isEqualTo(dealerId);
        assertThatThrownBy(() -> service.getByVin(VIN)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsDuplicateCreation() {
        add(VIN);
        assertThatThrownBy(() -> add(" wba12345678901234 ")).isInstanceOf(BusinessConflictException.class)
                .extracting("code").isEqualTo("VIN_ALREADY_EXISTS");
    }

    @Test
    void rejectsDuplicateUpdate() {
        add(VIN);
        UUID id = add(SECOND).id();
        assertThatThrownBy(() -> service.update(id, new UpdateExemplaireRequest(VIN, "Noir", 20)))
                .isInstanceOf(BusinessConflictException.class).extracting("code").isEqualTo("VIN_ALREADY_EXISTS");
    }

    @Test
    void validatesFormAndStatus() {
        assertThatThrownBy(() -> service.create(new CreateExemplaireRequest(modelId, dealerId,
                "WBI12345678901234", "  ", -1))).isInstanceOfSatisfying(ConstraintViolationException.class,
                ex -> assertThat(ex.getConstraintViolations()).hasSize(3));
        assertThatThrownBy(() -> change(UUID.randomUUID(), null)).isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> service.list(0, 10, Sort.unsorted())).isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void rejectsMissingReferences() {
        assertThatThrownBy(() -> service.create(new CreateExemplaireRequest(modelId, UUID.randomUUID(), VIN, "Noir", 0)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.create(new CreateExemplaireRequest(UUID.randomUUID(), dealerId, VIN, "Noir", 0)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> change(UUID.randomUUID(), VENDU)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void paginatesAndFiltersByStatus() {
        var second = add(SECOND);
        var first = add(VIN);
        change(second.id(), RESERVE);
        em.clear();
        assertThat(service.list(1, 1, Sort.unsorted()).items()).containsExactly(first);
        assertThat(service.listByModel(modelId, null, 1, 1, Sort.by("vin")).totalPages()).isEqualTo(2);
        assertThat(service.listByModel(modelId, DISPONIBLE, 1, 5, Sort.by("mileageKm")).items())
                .containsExactly(first);
    }

    @Test
    void handlesCancellationMaintenanceSaleAndDelivery() {
        UUID id = add(VIN).id();
        for (var status : new StatutVehicule[]{RESERVE, DISPONIBLE, EN_MAINTENANCE,
                DISPONIBLE, RESERVE, VENDU, LIVRE}) {
            assertThat(change(id, status).status()).isEqualTo(status);
        }
        em.clear();
        assertThat(service.getById(id).status()).isEqualTo(LIVRE);
        assertThatThrownBy(() -> change(id, DISPONIBLE)).isInstanceOf(BusinessConflictException.class);
    }

    @Test
    void blocksDoubleReservation() {
        UUID id = add(VIN).id();
        change(id, RESERVE);
        assertThatThrownBy(() -> change(id, RESERVE)).isInstanceOf(BusinessConflictException.class);
    }

    @Test
    void blocksReservationOnInactiveModel() {
        UUID id = add(VIN).id();
        em.find(ModeleVehicule.class, modelId).setActif(false);
        em.flush();
        em.clear();
        assertThatThrownBy(() -> change(id, RESERVE)).isInstanceOf(BusinessConflictException.class)
                .extracting("code").isEqualTo("MODEL_INACTIVE");
    }

    @ParameterizedTest
    @EnumSource(value = StatutVehicule.class, names = {"EN_TRANSFERT", "LIVRE"})
    void blocksDirectTransferOrDelivery(StatutVehicule status) {
        UUID id = add(VIN).id();
        assertThatThrownBy(() -> change(id, status)).isInstanceOf(BusinessConflictException.class)
                .extracting("code").isEqualTo("INVALID_STATUS_TRANSITION");
    }

    @Test
    void retirementIsFinal() {
        UUID id = add(VIN).id();
        change(id, RETIRE);
        assertThatThrownBy(() -> change(id, DISPONIBLE)).isInstanceOf(BusinessConflictException.class);
    }

    @Test
    void protectsInTransitVehicle() {
        UUID id = add(VIN).id();
        var car = em.find(ExemplaireVehicule.class, id);
        car.setStatut(EN_TRANSFERT);
        car.setConcession(null);
        em.flush();
        em.clear();
        assertThatThrownBy(() -> service.update(id, new UpdateExemplaireRequest(SECOND, "Noir", 20)))
                .isInstanceOf(BusinessConflictException.class).extracting("code").isEqualTo("TRANSFER_IN_PROGRESS");
    }
}
