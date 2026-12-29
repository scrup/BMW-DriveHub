package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.request.CreateTransfertRequest;
import com.bmw.catalogue.dto.response.PaginatedResponse;
import com.bmw.catalogue.dto.response.TransfertResponse;
import com.bmw.catalogue.entity.Concession;
import com.bmw.catalogue.entity.ExemplaireVehicule;
import com.bmw.catalogue.entity.Transfert;
import com.bmw.catalogue.enums.StatutTransfert;
import com.bmw.catalogue.exception.BusinessConflictException;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import com.bmw.catalogue.mapper.TransfertMapper;
import com.bmw.catalogue.repository.ConcessionRepository;
import com.bmw.catalogue.repository.ExemplaireVehiculeRepository;
import com.bmw.catalogue.repository.TransfertRepository;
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

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static com.bmw.catalogue.enums.StatutTransfert.*;
import static com.bmw.catalogue.enums.StatutVehicule.DISPONIBLE;
import static com.bmw.catalogue.enums.StatutVehicule.EN_TRANSFERT;

@Service
@Profile("!bootstrap")
@Validated
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TransfertService {
    private static final Map<String, String> SORT_FIELDS = Map.of(
            "id", "id", "requestedAt", "dateDemande", "shippedAt", "dateExpedition",
            "receivedAt", "dateReception", "status", "statut");
    private static final String ALREADY_ACTIVE = "Cet exemplaire a déjà un transfert actif.";

    private final TransfertRepository transfers;
    private final ExemplaireVehiculeRepository vehicles;
    private final ConcessionRepository dealerships;
    private final StockService stocks;
    private final TransfertMapper mapper;

    @Transactional
    public TransfertResponse create(@NotNull @Valid CreateTransfertRequest request) {
        var vehicle = lockVehicle(request.instanceId());
        var origin = requireDealership(request.originId());
        var destination = requireDealership(request.destinationId());
        if (transfers.findActiveByExemplaireId(request.instanceId()).isPresent()) {
            throw new BusinessConflictException("TRANSFER_IN_PROGRESS", ALREADY_ACTIVE);
        }
        if (vehicle.getStatut() != DISPONIBLE) {
            throw new BusinessConflictException("VEHICLE_UNAVAILABLE", "Cet exemplaire est indisponible.");
        }
        checkOrigin(vehicle, origin);
        var transfer = mapper.toEntity(request, vehicle, origin, destination);
        vehicle.setStatut(EN_TRANSFERT);
        try {
            transfers.saveAndFlush(transfer);
        } catch (DataIntegrityViolationException ex) {
            if (ex.getCause() instanceof ConstraintViolationException constraint
                    && "uk_transferts_actif".equals(constraint.getConstraintName())) {
                throw new BusinessConflictException("TRANSFER_IN_PROGRESS", ALREADY_ACTIVE, ex);
            }
            throw ex;
        }
        stocks.synchronize(vehicle.getModele().getId(), origin.getId());
        return mapper.toResponse(transfer);
    }

    @Transactional
    public TransfertResponse ship(@NotNull UUID id) {
        var transfer = lockTransfer(id, DEMANDE);
        var vehicle = lockInTransit(transfer);
        vehicle.setConcession(null);
        transfer.setDateExpedition(nowFrom(transfer.getDateDemande()));
        transfer.setStatut(EXPEDIE);
        transfers.flush();
        return mapper.toResponse(transfer);
    }

    @Transactional
    public TransfertResponse receive(@NotNull UUID id) {
        var transfer = lockTransfer(id, EXPEDIE);
        var vehicle = lockInTransit(transfer);
        transfer.setDateReception(nowFrom(transfer.getDateExpedition()));
        transfer.setStatut(RECEPTIONNE);
        return release(transfer, vehicle, transfer.getDestination());
    }

    @Transactional
    public TransfertResponse cancel(@NotNull UUID id) {
        var transfer = lockTransfer(id, DEMANDE);
        var vehicle = lockInTransit(transfer);
        transfer.setStatut(ANNULE);
        return release(transfer, vehicle, transfer.getOrigine());
    }

    public TransfertResponse getById(@NotNull UUID id) {
        return mapper.toResponse(transfers.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Transfert", id)));
    }

    public PaginatedResponse<TransfertResponse> list(StatutTransfert status, @Positive int page,
                                                     @Positive int pageSize, @NotNull Sort sort) {
        var order = sort.isSorted() ? sort : Sort.by("requestedAt").descending();
        var pageable = ReferenceDataSupport.page(page, pageSize, order, SORT_FIELDS);
        var results = status == null ? transfers.findAll(pageable) : transfers.findByStatut(status, pageable);
        return PaginatedResponse.from(results.map(mapper::toResponse));
    }

    private TransfertResponse release(Transfert transfer, ExemplaireVehicule vehicle, Concession location) {
        vehicle.setConcession(location);
        vehicle.setStatut(DISPONIBLE);
        transfers.flush();
        stocks.synchronize(vehicle.getModele().getId(), location.getId());
        return mapper.toResponse(transfer);
    }

    private Transfert lockTransfer(UUID id, StatutTransfert expected) {
        var transfer = transfers.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Transfert", id));
        if (transfer.getStatut() != expected) {
            throw new BusinessConflictException("INVALID_TRANSFER_STATUS",
                    "Statut attendu " + expected + ", statut actuel " + transfer.getStatut());
        }
        return transfer;
    }

    private ExemplaireVehicule lockInTransit(Transfert transfer) {
        var vehicle = lockVehicle(transfer.getExemplaire().getId());
        if (vehicle.getStatut() != EN_TRANSFERT
                || (transfer.getStatut() == EXPEDIE && vehicle.getConcession() != null)) {
            throw new BusinessConflictException("TRANSFER_VEHICLE_MISMATCH",
                    "L’état de l’exemplaire est incompatible avec le transfert.");
        }
        if (transfer.getStatut() == DEMANDE) {
            checkOrigin(vehicle, transfer.getOrigine());
        }
        return vehicle;
    }

    private void checkOrigin(ExemplaireVehicule vehicle, Concession origin) {
        if (vehicle.getConcession() == null || !origin.getId().equals(vehicle.getConcession().getId())) {
            throw new BusinessConflictException("INVALID_TRANSFER_ORIGIN",
                    "L’exemplaire ne se trouve pas dans la concession de départ.");
        }
    }

    private ExemplaireVehicule lockVehicle(UUID id) {
        return vehicles.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Exemplaire", id));
    }

    private Concession requireDealership(UUID id) {
        return dealerships.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Concession", id));
    }

    private Instant nowFrom(Instant previous) {
        Instant now = Instant.now();
        return now.isBefore(previous) ? previous : now;
    }
}
