package com.bmw.catalogue.service;

import com.bmw.catalogue.exception.InvalidFieldException;
import com.bmw.catalogue.dto.Vin;
import com.bmw.catalogue.dto.request.CreateExemplaireRequest;
import com.bmw.catalogue.dto.request.UpdateExemplaireRequest;
import com.bmw.catalogue.dto.request.UpdateStatutVehiculeRequest;
import com.bmw.catalogue.dto.response.ExemplaireResponse;
import com.bmw.catalogue.dto.response.PaginatedResponse;
import com.bmw.catalogue.entity.ExemplaireVehicule;
import com.bmw.catalogue.enums.StatutVehicule;
import com.bmw.catalogue.exception.BusinessConflictException;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import com.bmw.catalogue.mapper.ExemplaireVehiculeMapper;
import com.bmw.catalogue.repository.ConcessionRepository;
import com.bmw.catalogue.repository.ExemplaireVehiculeRepository;
import com.bmw.catalogue.repository.ModeleVehiculeRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Map;
import java.util.UUID;

import static com.bmw.catalogue.enums.StatutVehicule.*;

@Service
@Profile("!bootstrap")
@Validated
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ExemplaireVehiculeService {
    private static final Map<String, String> SORT_FIELDS = Map.of(
            "id", "id", "vin", "vin", "exteriorColor", "couleur",
            "mileageKm", "kilometrage", "status", "statut");
    private static final String DUPLICATE_VIN = "Un exemplaire possède déjà ce VIN.";

    private final ExemplaireVehiculeRepository instances;
    private final ModeleVehiculeRepository models;
    private final ConcessionRepository dealerships;
    private final ExemplaireVehiculeMapper mapper;
    private final StockService stockService;

    @Transactional
    public ExemplaireResponse create(@NotNull @Valid CreateExemplaireRequest request) {
        var model = models.findById(request.modelId())
                .orElseThrow(() -> new ResourceNotFoundException("Modèle", request.modelId()));
        var dealer = dealerships.findById(request.dealershipId())
                .orElseThrow(() -> new ResourceNotFoundException("Concession", request.dealershipId()));
        if (instances.existsByVin(request.vin())) {
            throw new BusinessConflictException("VIN_ALREADY_EXISTS", DUPLICATE_VIN);
        }
        return persist(mapper.toEntity(request, model, dealer));
    }

    public ExemplaireResponse getById(@NotNull UUID id) {
        return mapper.toResponse(instances.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Exemplaire", id)));
    }

    public ExemplaireResponse getByVin(@NotBlank String vin) {
        String normalized = Vin.normalize(vin);
        if (!normalized.matches(Vin.FORMAT)) {
            throw new InvalidFieldException("vin", "Format de VIN invalide");
        }
        return mapper.toResponse(instances.findByVin(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("Exemplaire", normalized)));
    }

    public PaginatedResponse<ExemplaireResponse> list(
            @Positive int page, @Positive int pageSize, @NotNull Sort sort) {
        return PaginatedResponse.from(instances.findAll(pageRequest(page, pageSize, sort))
                .map(mapper::toResponse));
    }

    public PaginatedResponse<ExemplaireResponse> listByModel(
            @NotNull UUID modelId, StatutVehicule status,
            @Positive int page, @Positive int pageSize, @NotNull Sort sort) {
        if (!models.existsById(modelId)) {
            throw new ResourceNotFoundException("Modèle", modelId);
        }
        var pageable = pageRequest(page, pageSize, sort);
        var results = status == null ? instances.findByModele_Id(modelId, pageable)
                : instances.findByModele_IdAndStatut(modelId, status, pageable);
        return PaginatedResponse.from(results.map(mapper::toResponse));
    }

    @Transactional
    public ExemplaireResponse update(@NotNull UUID id, @NotNull @Valid UpdateExemplaireRequest request) {
        var vehicle = lock(id);
        if (vehicle.getStatut() == EN_TRANSFERT) {
            throw new BusinessConflictException("TRANSFER_IN_PROGRESS", "Un transfert est en cours.");
        }
        if (instances.existsByVinAndIdNot(request.vin(), id)) {
            throw new BusinessConflictException("VIN_ALREADY_EXISTS", DUPLICATE_VIN);
        }
        mapper.update(request, vehicle);
        return persist(vehicle);
    }

    @Transactional
    public ExemplaireResponse updateStatus(@NotNull UUID id, @NotNull @Valid UpdateStatutVehiculeRequest request) {
        var vehicle = lock(id);
        var current = vehicle.getStatut();
        var next = request.status();
        if (!canTransition(current, next)) {
            throw new BusinessConflictException("INVALID_STATUS_TRANSITION",
                    "Transition interdite de " + current + " vers " + next);
        }
        if (next == RESERVE && !vehicle.getModele().isActif()) {
            throw new BusinessConflictException("MODEL_INACTIVE", "Ce modèle est désactivé.");
        }
        vehicle.setStatut(next);
        return persist(vehicle);
    }

    private boolean canTransition(StatutVehicule current, StatutVehicule next) {
        return switch (current) {
            case DISPONIBLE -> next == RESERVE || next == VENDU || next == EN_MAINTENANCE || next == RETIRE;
            case RESERVE -> next == DISPONIBLE || next == VENDU;
            case EN_MAINTENANCE -> next == DISPONIBLE || next == RETIRE;
            case VENDU -> next == LIVRE;
            case LIVRE, RETIRE, EN_TRANSFERT -> false;
        };
    }

    private ExemplaireVehicule lock(UUID id) {
        return instances.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Exemplaire", id));
    }

    private PageRequest pageRequest(int page, int size, Sort sort) {
        return ReferenceDataSupport.page(page, size, sort.isSorted() ? sort : Sort.by("vin"), SORT_FIELDS);
    }

    private ExemplaireResponse persist(ExemplaireVehicule vehicle) {
        vehicle.setCouleur(vehicle.getCouleur().strip());
        try {
            instances.saveAndFlush(vehicle);
        } catch (DataIntegrityViolationException ex) {
            if (ex.getCause() instanceof ConstraintViolationException constraint
                    && "uk_exemplaires_vin".equals(constraint.getConstraintName())) {
                throw new BusinessConflictException("VIN_ALREADY_EXISTS", DUPLICATE_VIN, ex);
            }
            throw ex;
        }
        stockService.synchronize(vehicle.getModele().getId(), vehicle.getConcession().getId());
        return mapper.toResponse(vehicle);
    }
}
