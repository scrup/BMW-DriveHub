package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.FuelType;
import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.exception.BusinessConflictException;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = {
        "spring.datasource.url=${CATALOGUE_TEST_URL}",
        "spring.datasource.username=${CATALOGUE_TEST_USER}",
        "spring.datasource.password=${CATALOGUE_TEST_PASSWORD}"
})
@ActiveProfiles("dev")
@Transactional
class ModelCatalogueIT {
    @Autowired CategorieService categories;
    @Autowired ModeleVehiculeService models;
    @Autowired CaracteristiqueService features;
    @Autowired EntityManager em;
    UUID category;
    UUID model;

    private ModeleVehiculeRequest input(UUID categoryId, String name, String price, List<String> photos) {
        return new ModeleVehiculeRequest(categoryId, name, "3.0", FuelType.HYBRID, 300,
                new BigDecimal(price), 2025, "Description", "X", "Sport", "/main", photos, true, false);
    }

    @BeforeEach
    void populate() {
        category = categories.create(new CategorieRequest("SUV", null)).id();
        model = models.create(input(category, "X5", "80000", List.of("b", "a"))).id();
        em.clear();
    }

    @Test
    void replacementChangesCategoryAndGalleryWithoutReactivating() {
        assertThat(models.getActiveById(model).galleryUrls()).containsExactly("b", "a");
        assertThat(models.getById(model).createdAt()).isNotNull();
        models.deactivate(model);
        UUID next = categories.create(new CategorieRequest("Touring", null)).id();
        models.update(model, input(next, "Touring", "70000", List.of("c")));
        em.clear();
        var result = models.getById(model);
        assertThat(result.category().id()).isEqualTo(next);
        assertThat(result.active()).isFalse();
        assertThat(result.galleryUrls()).containsExactly("c");
        assertThat(result.price()).isEqualByComparingTo("70000");
        assertThat(models.updateActivation(model, new UpdateActivationRequest(true)).active()).isTrue();
        em.clear();
        assertThat(models.getActiveById(model).model()).isEqualTo("Touring");
    }

    @Test
    void publicAndAdminPagesAreSeparated() {
        var second = models.create(input(category, "X1", "40000", null));
        assertThat(models.listActive(1, 1, Sort.by("price")).items().getFirst().id()).isEqualTo(second.id());
        models.deactivate(model);
        em.flush();
        em.clear();
        assertThat(models.list(null, 1, 1, Sort.by("year")).totalPages()).isEqualTo(2);
        assertThat(models.list(false, 1, 5, Sort.unsorted()).items().getFirst().id()).isEqualTo(model);
        assertThat(models.listActive(1, 5, Sort.unsorted()).total()).isOne();
        assertThatThrownBy(() -> models.getActiveById(model)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsUnknownCategory() {
        assertThatThrownBy(() -> models.update(model, input(UUID.randomUUID(), "X2", "90000", null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void validatesModelAndGallery() {
        assertThatThrownBy(() -> models.create(input(category, " ", "-1", List.of(" "))))
                .isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void featuresBelongToOneModelAndSurviveDeactivation() {
        UUID second = models.create(input(category, "X1", "50000", null)).id();
        var request = new CaracteristiqueRequest(" torqueNm ", " 450 ");
        var item = features.create(model, request);
        features.create(second, request);
        features.update(item.id(), new CaracteristiqueRequest("torqueNm", "510"));
        models.deactivate(model);
        em.flush();
        em.clear();
        assertThat(features.getById(item.id()).value()).isEqualTo("510");
        var page = features.listByModel(model, 1, 10, Sort.by("name"));
        assertThat(page.total()).isOne();
        assertThat(page.items().getFirst().modelId()).isEqualTo(model);
        features.delete(item.id());
        em.flush();
        em.clear();
        assertThat(features.listByModel(model, 1, 10, Sort.unsorted()).items()).isEmpty();
        assertThat(features.listByModel(second, 1, 10, Sort.unsorted()).total()).isOne();
        assertThatThrownBy(() -> features.getById(item.id())).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsDuplicateCreation() {
        features.create(model, new CaracteristiqueRequest("color", "Black"));
        assertThatThrownBy(() -> features.create(model, new CaracteristiqueRequest(" color ", "Blue")))
                .isInstanceOf(BusinessConflictException.class).extracting("code")
                .isEqualTo("CHARACTERISTIC_NAME_EXISTS");
    }

    @Test
    void rejectsDuplicateRename() {
        features.create(model, new CaracteristiqueRequest("color", "Black"));
        var item = features.create(model, new CaracteristiqueRequest("trim", "Sport"));
        assertThatThrownBy(() -> features.update(item.id(), new CaracteristiqueRequest("color", "Blue")))
                .isInstanceOf(BusinessConflictException.class);
    }

    @Test
    void rejectsMalformedNumericSpecifications() {
        assertThatThrownBy(() -> features.create(model, new CaracteristiqueRequest("topSpeedKmh", "200 km/h")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsUnknownModel() {
        assertThatThrownBy(() -> features.create(UUID.randomUUID(), new CaracteristiqueRequest("trim", "Sport")))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
