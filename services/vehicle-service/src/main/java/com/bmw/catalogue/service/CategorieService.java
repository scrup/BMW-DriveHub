package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.request.CategorieRequest;
import com.bmw.catalogue.dto.response.CategorieResponse;
import com.bmw.catalogue.dto.response.PaginatedResponse;
import com.bmw.catalogue.entity.Categorie;
import com.bmw.catalogue.exception.BusinessConflictException;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import com.bmw.catalogue.mapper.CategorieMapper;
import com.bmw.catalogue.repository.CategorieRepository;
import com.bmw.catalogue.repository.ModeleVehiculeRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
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
public class CategorieService {
    private static final Map<String, String> SORT_FIELDS = Map.of(
            "id", "id", "name", "nom", "description", "description");
    private static final String IN_USE = "Cette catégorie est associée à un ou plusieurs modèles.";
    private static final String DUPLICATE = "Une catégorie porte déjà ce nom.";

    private final CategorieRepository categories;
    private final ModeleVehiculeRepository models;
    private final CategorieMapper mapper;

    @Transactional
    public CategorieResponse create(@NotNull @Valid CategorieRequest request) {
        CategorieRequest input = normalize(request);
        if (categories.existsByNom(input.name())) {
            throw new BusinessConflictException("CATEGORY_NAME_EXISTS", DUPLICATE);
        }
        return persist(mapper.toEntity(input));
    }

    public CategorieResponse getById(@NotNull UUID id) {
        return mapper.toResponse(requireCategory(id));
    }

    public PaginatedResponse<CategorieResponse> list(@Positive int page, @Positive int pageSize,
                                                     @NotNull Sort sort) {
        var request = ReferenceDataSupport.page(page, pageSize, sort, SORT_FIELDS);
        return PaginatedResponse.from(categories.findAll(request).map(mapper::toResponse));
    }

    @Transactional
    public CategorieResponse update(@NotNull UUID id, @NotNull @Valid CategorieRequest request) {
        Categorie category = requireCategory(id);
        CategorieRequest input = normalize(request);
        if (categories.existsByNomAndIdNot(input.name(), id)) {
            throw new BusinessConflictException("CATEGORY_NAME_EXISTS", DUPLICATE);
        }
        mapper.update(input, category);
        return persist(category);
    }

    @Transactional
    public void delete(@NotNull UUID id) {
        Categorie category = requireCategory(id);
        if (models.existsByCategorie_Id(id)) {
            throw new BusinessConflictException("CATEGORY_IN_USE", IN_USE);
        }
        ReferenceDataSupport.delete(categories, category, "CATEGORY_IN_USE", IN_USE);
    }

    private Categorie requireCategory(UUID id) {
        return categories.findById(id).orElseThrow(() -> new ResourceNotFoundException("Catégorie", id));
    }

    private CategorieRequest normalize(CategorieRequest request) {
        return new CategorieRequest(request.name().strip(),
                request.description() == null ? null : request.description().strip());
    }

    private CategorieResponse persist(Categorie category) {
        try {
            return mapper.toResponse(categories.saveAndFlush(category));
        } catch (DataIntegrityViolationException ex) {
            // Une insertion concurrente peut survenir après le test d'existence.
            if (ex.getCause() instanceof ConstraintViolationException constraint
                    && "uk_categories_nom".equals(constraint.getConstraintName())) {
                throw new BusinessConflictException("CATEGORY_NAME_EXISTS", DUPLICATE, ex);
            }
            throw ex;
        }
    }
}
