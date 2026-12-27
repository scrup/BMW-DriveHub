package com.bmw.catalogue.service;

import com.bmw.catalogue.dto.*;
import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.dto.response.PaginatedResponse;
import com.bmw.catalogue.dto.response.VehicleComparisonResponse;
import com.bmw.catalogue.dto.response.VehicleResponse;
import com.bmw.catalogue.entity.*;
import com.bmw.catalogue.enums.StatutVehicule;
import com.bmw.catalogue.exception.BusinessConflictException;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import com.bmw.catalogue.mapper.CaracteristiqueMapper;
import com.bmw.catalogue.mapper.VehicleEnumMapper;
import com.bmw.catalogue.mapper.VehicleMapper;
import com.bmw.catalogue.repository.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.*;
import java.util.stream.Collectors;

import static com.bmw.catalogue.enums.StatutVehicule.*;

@Service
@Profile("!bootstrap")
@Validated
@RequiredArgsConstructor
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class VehicleService {
    private static final Set<String> KEYS = Set.of("torqueNm", "acceleration0To100", "topSpeedKmh",
            "transmission", "drivetrain", "rangeOrConsumption", "interiorTrim");
    private static final Set<StatutVehicule> VISIBLE = Set.of(DISPONIBLE, RESERVE, VENDU, EN_MAINTENANCE);
    private static final VehicleFilterRequest BY_IDS = new VehicleFilterRequest(null, null, null,
            null, null, null, null, null, 1, 3, null, null, null, null, null);

    private final VehicleViewRepository views;
    private final CategorieRepository categories;
    private final ModeleVehiculeRepository models;
    private final CaracteristiqueRepository features;
    private final ExemplaireVehiculeRepository instances;
    private final ModeleVehiculeService modelService;
    private final ExemplaireVehiculeService instanceService;
    private final StockService stockService;
    private final VehicleMapper mapper;
    private final VehicleEnumMapper enums;
    private final CaracteristiqueMapper featureMapper;

    public PaginatedResponse<VehicleResponse> list(@NotNull @Valid VehicleFilterRequest filter) {
        return search(filter);
    }

    public PaginatedResponse<VehicleResponse> search(@NotNull @Valid VehicleFilterRequest filter) {
        return read(filter, List.of());
    }

    public VehicleResponse getById(@NotNull UUID id) {
        return selected(List.of(id)).getFirst();
    }

    public List<VehicleResponse> compare(@NotNull @Valid CompareVehiclesRequest request) {
        return selected(request.ids());
    }

    private List<VehicleResponse> selected(List<UUID> ids) {
        var results = read(BY_IDS, ids).items().stream()
                .collect(Collectors.toMap(VehicleResponse::id, vehicle -> vehicle));
        return ids.stream().map(id -> requireResult(results, id)).toList();
    }

    // Comparaison technique indépendante de la présence d'un exemplaire en concession.
    public List<VehicleComparisonResponse> compareModels(@NotNull @Valid CompareVehiclesRequest request) {
        var active = models.findByIdInAndActifTrue(request.ids()).stream()
                .collect(Collectors.toMap(ModeleVehicule::getId, model -> model));
        var values = featuresByModel(request.ids());
        return request.ids().stream().map(id -> mapper.toComparison(requireResult(active, id),
                values.getOrDefault(id, List.of()))).toList();
    }

    private <T> T requireResult(Map<UUID, T> results, UUID id) {
        return Optional.ofNullable(results.get(id))
                .orElseThrow(() -> new ResourceNotFoundException("Véhicule", id));
    }

    private PaginatedResponse<VehicleResponse> read(VehicleFilterRequest filter, List<UUID> ids) {
        var categoryIds = matchingCategories(filter.bodyStyle()).stream().map(Categorie::getId)
                .filter(key -> filter.categoryId() == null || key.equals(filter.categoryId())).toList();
        var statuses = EnumSet.copyOf(VISIBLE);
        if (specified(filter.status())) {
            statuses.retainAll(Set.of(enums.toStatut(VehicleStatus.valueOf(filter.status()))));
        }
        if (filter.available() != null) {
            statuses.removeIf(status -> (status == DISPONIBLE) != filter.available());
        }
        var fuel = specified(filter.fuelType()) ? enums.toCarburant(FuelType.valueOf(filter.fuelType())) : null;
        var page = views.selectVins(filter, ids, categoryIds, statuses, fuel, KEYS);
        var data = assemble(page.getContent());
        return PaginatedResponse.from(page.map(data::get));
    }

    private Map<UUID, List<Caracteristique>> featuresByModel(List<UUID> ids) {
        return features.findByModele_IdInOrderByNomAsc(ids).stream()
                .collect(Collectors.groupingBy(c -> c.getModele().getId()));
    }

    private Map<String, VehicleResponse> assemble(List<String> vins) {
        if (vins.isEmpty()) return Map.of();
        var rows = views.loadViews(vins);
        var ids = rows.values().stream().map(row -> row.vehicle().getModele().getId()).toList();
        var byModel = featuresByModel(ids);
        Map<String, VehicleResponse> result = new HashMap<>();
        for (String vin : vins) {
            var row = rows.get(vin);
            if (row == null) throw new ResourceNotFoundException("Fiche véhicule", vin);
            var vehicle = row.vehicle();
            try {
                result.put(vin, mapper.toResponse(vehicle, row.stock(),
                        byModel.getOrDefault(vehicle.getModele().getId(), List.of())));
            } catch (IllegalArgumentException ex) {
                throw new BusinessConflictException("INVALID_VEHICLE_DATA",
                        "Fiche véhicule incompatible pour le VIN " + vin, ex);
            }
        }
        return result;
    }

    @Transactional
    public VehicleResponse create(@NotNull @Valid CreateVehicleRequest request) {
        var category = category(request.bodyStyle());
        var dealer = dealership(request.locationCenter());
        var model = models.saveAndFlush(mapper.toModel(request, category));
        saveSpecifications(model, request.specifications());
        // Le formulaire fournit un VIN. Seuls les exemplaires physiques déterminent la quantité.
        var car = instanceService.create(new CreateExemplaireRequest(model.getId(), dealer.getId(),
                request.vin(), request.specifications().exteriorColor(), request.mileageKm()));
        return changeStatus(car.id(), car.vin(), DISPONIBLE, request.status());
    }

    @Transactional
    public VehicleResponse update(@NotNull UUID id, @NotNull @Valid UpdateVehicleRequest request) {
        var model = activeModel(id);
        boolean physical = request.vin() != null || request.locationCenter() != null
                || request.specifications() != null || request.mileageKm() != null || request.status() != null;
        var car = physical ? lockInstance(id, request.vin()) : null;
        if (request.locationCenter() != null &&
                !dealership(request.locationCenter()).getId().equals(car.getConcession().getId())) {
            throw new BusinessConflictException("TRANSFER_REQUIRED", "Utilisez un transfert entre concessions.");
        }
        if (request.bodyStyle() != null) model.setCategorie(category(request.bodyStyle()));
        mapper.patchModel(request, model);
        models.flush();
        if (request.specifications() != null) saveSpecifications(model, request.specifications());
        if (car == null) {
            if (request.stockQuantity() != null) return reconcile(id, request.stockQuantity());
            return getById(id);
        }
        if (request.vin() != null || request.specifications() != null || request.mileageKm() != null) {
            instanceService.update(car.getId(), new UpdateExemplaireRequest(
                    Objects.requireNonNullElse(request.vin(), car.getVin()),
                    request.specifications() == null ? car.getCouleur() : request.specifications().exteriorColor(),
                    Objects.requireNonNullElse(request.mileageKm(), car.getKilometrage())));
        }
        return changeStatus(car.getId(), car.getVin(), car.getStatut(), request.status());
    }

    @Transactional
    public VehicleResponse updateAvailability(@NotNull UUID id, @NotNull @Valid UpdateAvailabilityRequest request) {
        activeModel(id);
        var car = lockInstance(id, null);
        return changeStatus(car.getId(), car.getVin(), car.getStatut(), request.status());
    }

    private VehicleResponse changeStatus(UUID id, String vin, StatutVehicule current, VehicleStatus status) {
        if (status != null && current != enums.toStatut(status)) {
            instanceService.updateStatus(id, new UpdateStatutVehiculeRequest(enums.toStatut(status)));
        }
        return assemble(List.of(vin)).get(vin);
    }

    @Transactional
    public VehicleResponse updateStock(@NotNull UUID id, @NotNull @Valid UpdateStockRequest request) {
        activeModel(id);
        return reconcile(id, request.stockQuantity());
    }

    private VehicleResponse reconcile(UUID id, int expected) {
        var car = lockInstance(id, null);
        var stock = stockService.synchronize(id, car.getConcession().getId());
        if (stock.stockQuantity() != expected) {
            throw new BusinessConflictException("STOCK_QUANTITY_MISMATCH",
                    "Le stock doit correspondre au nombre d'exemplaires disponibles.");
        }
        return assemble(List.of(car.getVin())).get(car.getVin());
    }

    @Transactional
    public void remove(@NotNull UUID id) {
        modelService.deactivate(id);
    }

    private ModeleVehicule activeModel(UUID id) {
        return views.lockModel(id).filter(ModeleVehicule::isActif)
                .orElseThrow(() -> new ResourceNotFoundException("Modèle actif", id));
    }

    private ExemplaireVehicule lockInstance(UUID modelId, String vin) {
        var ids = views.instanceIds(modelId, null);
        if (ids.isEmpty()) throw new ResourceNotFoundException("Exemplaire du modèle", modelId);
        UUID target = ids.getFirst();
        if (ids.size() > 1) {
            if (vin == null) throw ambiguous();
            target = views.instanceIds(modelId, vin).stream().findFirst().orElseThrow(this::ambiguous);
        }
        var car = instances.findByIdForUpdate(target).orElseThrow(this::ambiguous);
        if (!VISIBLE.contains(car.getStatut()) || (ids.size() > 1 && !car.getVin().equals(vin))) {
            throw ambiguous();
        }
        return car;
    }

    private BusinessConflictException ambiguous() {
        return new BusinessConflictException("INSTANCE_REQUIRED", "Sélectionnez un exemplaire modifiable par VIN.");
    }

    private void saveSpecifications(ModeleVehicule model, VehicleSpecifications specs) {
        var existing = new TreeMap<String, Caracteristique>(String.CASE_INSENSITIVE_ORDER);
        features.findByModele_IdInOrderByNomAsc(List.of(model.getId())).forEach(c -> existing.put(c.getNom(), c));
        var values = mapper.toCharacteristics(specs).stream().map(request -> {
            var entity = existing.get(request.name());
            if (entity == null) return featureMapper.toEntity(request, model);
            featureMapper.update(request, entity);
            return entity;
        }).toList();
        features.saveAllAndFlush(values);
    }

    private boolean specified(String value) {
        return value != null && !"ALL".equals(value);
    }

    private List<Categorie> matchingCategories(String style) {
        return categories.findAll().stream().filter(category -> {
            try {
                var code = enums.toBodyStyle(category.getNom());
                return !specified(style) || code.name().equals(style);
            } catch (IllegalArgumentException unsupported) {
                return false;
            }
        }).toList();
    }

    private Categorie category(BodyStyle style) {
        var matches = matchingCategories(style.name());
        if (matches.isEmpty()) throw new ResourceNotFoundException("Catégorie", style.name());
        if (matches.size() > 1) throw new BusinessConflictException("AMBIGUOUS_CATEGORY", "Catégorie ambiguë.");
        return matches.getFirst();
    }

    private Concession dealership(String name) {
        var matches = views.dealerships(name);
        if (matches.isEmpty()) throw new ResourceNotFoundException("Concession", name);
        if (matches.size() > 1) throw new BusinessConflictException("AMBIGUOUS_DEALERSHIP", "Concession ambiguë.");
        return matches.getFirst();
    }
}
