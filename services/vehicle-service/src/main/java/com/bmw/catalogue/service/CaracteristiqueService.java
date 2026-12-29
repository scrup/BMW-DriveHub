package com.bmw.catalogue.service;

import com.bmw.catalogue.exception.InvalidFieldException;
import com.bmw.catalogue.dto.request.CaracteristiqueRequest;
import com.bmw.catalogue.dto.response.CaracteristiqueResponse;
import com.bmw.catalogue.dto.response.PaginatedResponse;
import com.bmw.catalogue.entity.Caracteristique;
import com.bmw.catalogue.entity.ModeleVehicule;
import com.bmw.catalogue.exception.BusinessConflictException;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import com.bmw.catalogue.mapper.CaracteristiqueMapper;
import com.bmw.catalogue.repository.CaracteristiqueRepository;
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
public class CaracteristiqueService {
    private static final Map<String, String> SORT_FIELDS = Map.of("id", "id", "name", "nom", "value", "valeur");
    private static final String DUPLICATE = "Une caractéristique porte déjà ce nom pour ce modèle.";
    private static final String CODE = "CHARACTERISTIC_NAME_EXISTS";

    private final CaracteristiqueRepository characteristics;
    private final ModeleVehiculeRepository models;
    private final CaracteristiqueMapper mapper;

    @Transactional
    public CaracteristiqueResponse create(@NotNull UUID modelId, @NotNull @Valid CaracteristiqueRequest request) {
        ModeleVehicule model = requireModel(modelId);
        var input = normalize(request);
        if (characteristics.existsByModele_IdAndNom(modelId, input.name())) {
            throw new BusinessConflictException(CODE, DUPLICATE);
        }
        return persist(mapper.toEntity(input, model));
    }

    public CaracteristiqueResponse getById(@NotNull UUID id) {
        return mapper.toResponse(requireCharacteristic(id));
    }

    public PaginatedResponse<CaracteristiqueResponse> listByModel(
            @NotNull UUID modelId, @Positive int page, @Positive int pageSize, @NotNull Sort sort) {
        requireModel(modelId);
        var pageable = ReferenceDataSupport.page(page, pageSize, sort, SORT_FIELDS);
        return PaginatedResponse.from(characteristics.findByModele_Id(modelId, pageable).map(mapper::toResponse));
    }

    @Transactional
    public CaracteristiqueResponse update(@NotNull UUID id, @NotNull @Valid CaracteristiqueRequest request) {
        Caracteristique entity = requireCharacteristic(id);
        var input = normalize(request);
        if (characteristics.existsByModele_IdAndNomAndIdNot(entity.getModele().getId(), input.name(), id)) {
            throw new BusinessConflictException(CODE, DUPLICATE);
        }
        mapper.update(input, entity);
        return persist(entity);
    }

    @Transactional
    public void delete(@NotNull UUID id) {
        characteristics.delete(requireCharacteristic(id));
    }

    private ModeleVehicule requireModel(UUID id) {
        return models.findById(id).orElseThrow(() -> new ResourceNotFoundException("Modèle", id));
    }

    private Caracteristique requireCharacteristic(UUID id) {
        return characteristics.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Caractéristique", id));
    }

    private CaracteristiqueRequest normalize(CaracteristiqueRequest request) {
        String name = request.name().strip();
        String value = request.value().strip();
        if (name.equals("torqueNm") || name.equals("topSpeedKmh")) {
            try {
                int number = Integer.parseInt(value);
                if (number <= 0) {
                    throw new InvalidFieldException("value", name + " doit être strictement positif");
                }
                value = Integer.toString(number);
            } catch (NumberFormatException ex) {
                throw new InvalidFieldException("value", name + " doit être un entier sans unité", ex);
            }
        }
        return new CaracteristiqueRequest(name, value);
    }

    private CaracteristiqueResponse persist(Caracteristique entity) {
        try {
            return mapper.toResponse(characteristics.saveAndFlush(entity));
        } catch (DataIntegrityViolationException ex) {
            if (ex.getCause() instanceof ConstraintViolationException constraint
                    && "uk_caracteristiques".equals(constraint.getConstraintName())) {
                throw new BusinessConflictException(CODE, DUPLICATE, ex);
            }
            throw ex;
        }
    }
}
