package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.request.CategorieRequest;
import com.bmw.catalogue.dto.request.ConcessionRequest;
import com.bmw.catalogue.entity.*;
import com.bmw.catalogue.enums.Carburant;
import com.bmw.catalogue.enums.StatutTransfert;
import com.bmw.catalogue.exception.BusinessConflictException;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=${CATALOGUE_TEST_URL}",
        "spring.datasource.username=${CATALOGUE_TEST_USER}",
        "spring.datasource.password=${CATALOGUE_TEST_PASSWORD}"
})
@ActiveProfiles("dev")
class ReferenceDataIT {
    @Autowired CategorieService categories;
    @Autowired ConcessionService dealers;
    @Autowired EntityManager em;

    private ConcessionRequest dealer(String name, String city) {
        return new ConcessionRequest(name, " Rue A ", city, " +216 001 ");
    }

    @Test
    void servicesCommitUpdatesAndDeleteUnusedResources() {
        var cat = categories.create(new CategorieRequest(" SUV ", null));
        var site = dealers.create(dealer(" Agence ", " Tunis "));
        assertThat(categories.getById(cat.id()).name()).isEqualTo("SUV");
        assertThat(dealers.getById(site.id()).phone()).isEqualTo("+216 001");
        categories.update(cat.id(), new CategorieRequest("SUV", "Nouvelle description"));
        dealers.update(site.id(), dealer("Agence", "Sfax"));
        assertThat(categories.getById(cat.id()).description()).isEqualTo("Nouvelle description");
        assertThat(dealers.getById(site.id()).city()).isEqualTo("Sfax");
        categories.delete(cat.id());
        dealers.delete(site.id());
        assertThatThrownBy(() -> categories.getById(cat.id())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> dealers.getById(site.id())).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void invalidRequestsAreRejectedBySpringValidation() {
        assertThatThrownBy(() -> categories.create(new CategorieRequest(" ", null)))
                .isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> dealers.create(dealer("Agence", "x".repeat(101))))
                .isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> dealers.list(null, 0, 10, Sort.unsorted()))
                .isInstanceOf(ConstraintViolationException.class);
        assertThatThrownBy(() -> categories.list(1, 10, Sort.by("unknown")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> categories.update(UUID.randomUUID(), new CategorieRequest("Test", null)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> dealers.delete(UUID.randomUUID())).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    @Transactional
    void duplicateCreateIsRejectedAfterTrimming() {
        categories.create(new CategorieRequest("Touring", null));
        assertThatThrownBy(() -> categories.create(new CategorieRequest(" Touring ", null)))
                .isInstanceOf(BusinessConflictException.class).extracting("code").isEqualTo("CATEGORY_NAME_EXISTS");
    }

    @Test
    @Transactional
    void categoryListAndDuplicateRename() {
        categories.create(new CategorieRequest("SUV", null));
        var cat = categories.create(new CategorieRequest("Sedan", null));
        var page = categories.list(2, 1, Sort.by("name"));
        assertThat(page.page()).isEqualTo(2);
        assertThat(page.total()).isEqualTo(2);
        assertThat(page.items()).hasSize(1);
        assertThatThrownBy(() -> categories.update(cat.id(), new CategorieRequest("SUV", null)))
                .isInstanceOf(BusinessConflictException.class).extracting("code").isEqualTo("CATEGORY_NAME_EXISTS");
    }

    @Test
    @Transactional
    void cityFilterAndStablePaginationAllowRepeatedNames() {
        dealers.create(dealer("B", "Tunis"));
        dealers.create(dealer("A", "TUNIS"));
        dealers.create(dealer("A", "Sfax"));
        var result = dealers.list(" tunis ", 1, 1, Sort.by("name"));
        assertThat(result.page()).isOne();
        assertThat(result.items().getFirst().name()).isEqualTo("A");
        assertThat(result.total()).isEqualTo(2);
        assertThat(result.totalPages()).isEqualTo(2);
        assertThat(dealers.list(" ", 1, 10, Sort.unsorted()).total()).isEqualTo(3);
    }

    private ModeleVehicule createModel() {
        var category = new Categorie("SUV");
        em.persist(category);
        var model = new ModeleVehicule(category, "X5", "V6", Carburant.ESSENCE,
                300, new BigDecimal("60000"), 2025);
        model.setActif(false);
        em.persist(model);
        return model;
    }

    @Test
    @Transactional
    void inactiveModelStillProtectsCategory() {
        UUID id = createModel().getCategorie().getId();
        assertThatThrownBy(() -> categories.delete(id))
                .isInstanceOf(BusinessConflictException.class).extracting("code").isEqualTo("CATEGORY_IN_USE");
    }

    @ParameterizedTest
    @ValueSource(strings = {"stock", "instance", "origin", "destination"})
    @Transactional
    void foreignKeysProtectDealershipAndTransferHistory(String relation) {
        var model = createModel();
        var site = new Concession("A", "Rue A", "Tunis", "111");
        var other = new Concession("B", "Rue B", "Sfax", "222");
        em.persist(site);
        em.persist(other);
        if (relation.equals("stock")) {
            em.persist(new Stock(model, site, 0));
        } else {
            var car = new ExemplaireVehicule(model, relation.equals("instance") ? site : other,
                    "WBA12345678901234", "Bleu", 0);
            em.persist(car);
            if (!relation.equals("instance")) {
                var transfer = relation.equals("origin") ? new Transfert(car, site, other)
                        : new Transfert(car, other, site);
                transfer.setStatut(StatutTransfert.ANNULE);
                em.persist(transfer);
            }
        }
        em.flush();
        em.clear();
        assertThatThrownBy(() -> dealers.delete(site.getId()))
                .isInstanceOf(BusinessConflictException.class).extracting("code").isEqualTo("DEALERSHIP_IN_USE");
    }
}
