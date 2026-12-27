package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.request.ModeleVehiculeRequest;
import com.bmw.catalogue.dto.request.UpdateActivationRequest;
import com.bmw.catalogue.dto.response.ModeleVehiculeResponse;
import com.bmw.catalogue.dto.response.PaginatedResponse;
import com.bmw.catalogue.entity.Categorie;
import com.bmw.catalogue.entity.ModeleVehicule;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import com.bmw.catalogue.mapper.ModeleVehiculeMapper;
import com.bmw.catalogue.repository.CategorieRepository;
import com.bmw.catalogue.repository.ModeleVehiculeRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Map;
import java.util.UUID;

@Service
@Profile("!bootstrap")
@Validated
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ModeleVehiculeService {
    private static final Map<String, String> SORT_FIELDS = Map.of(
            "id", "id", "model", "nom", "price", "prixBase", "year", "anneeModele",
            "horsepower", "puissance", "series", "serie", "active", "actif",
            "createdAt", "createdAt", "updatedAt", "updatedAt");

    private final ModeleVehiculeRepository models;
    private final CategorieRepository categories;
    private final ModeleVehiculeMapper mapper;

    @Transactional
    public ModeleVehiculeResponse create(@NotNull @Valid ModeleVehiculeRequest request) {
        Categorie category = requireCategory(request.categoryId());
        ModeleVehicule model = mapper.toEntity(request, category);
        return mapper.toResponse(models.saveAndFlush(model));
    }

    public ModeleVehiculeResponse getById(@NotNull UUID id) {
        return mapper.toResponse(requireModel(id));
    }

    public ModeleVehiculeResponse getActiveById(@NotNull UUID id) {
        return mapper.toResponse(models.findByIdAndActifTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Modèle", id)));
    }

    public PaginatedResponse<ModeleVehiculeResponse> listActive(
            @Positive int page, @Positive int pageSize, @NotNull Sort sort) {
        return list(true, page, pageSize, sort);
    }

    public PaginatedResponse<ModeleVehiculeResponse> list(
            Boolean active, @Positive int page, @Positive int pageSize, @NotNull Sort sort) {
        var pageable = ReferenceDataSupport.page(page, pageSize, sort, SORT_FIELDS);
        Specification<ModeleVehicule> filter = (root, query, cb) ->
                active == null ? cb.conjunction() : cb.equal(root.get("actif"), active);
        return PaginatedResponse.from(models.findAll(filter, pageable).map(mapper::toResponse));
    }

    @Transactional
    public ModeleVehiculeResponse update(@NotNull UUID id, @NotNull @Valid ModeleVehiculeRequest request) {
        ModeleVehicule model = requireModel(id);
        mapper.replace(request, requireCategory(request.categoryId()), model);
        models.flush();
        return mapper.toResponse(model);
    }

    @Transactional
    public ModeleVehiculeResponse updateActivation(@NotNull UUID id, @NotNull @Valid UpdateActivationRequest request) {
        ModeleVehicule model = requireModel(id);
        mapper.applyActivation(request, model);
        models.flush();
        return mapper.toResponse(model);
    }

    @Transactional
    public void deactivate(@NotNull UUID id) {
        requireModel(id).setActif(false);
    }

    private ModeleVehicule requireModel(UUID id) {
        return models.findById(id).orElseThrow(() -> new ResourceNotFoundException("Modèle", id));
    }

    private Categorie requireCategory(UUID id) {
        return categories.findById(id).orElseThrow(() -> new ResourceNotFoundException("Catégorie", id));
    }
}
