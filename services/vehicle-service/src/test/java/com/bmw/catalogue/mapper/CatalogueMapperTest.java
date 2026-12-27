package com.bmw.catalogue.mapper;

import com.bmw.catalogue.dto.*;
import com.bmw.catalogue.dto.request.*;
import com.bmw.catalogue.entity.*;
import com.bmw.catalogue.enums.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@ActiveProfiles("bootstrap")
class CatalogueMapperTest {
    @Autowired CategorieMapper categories;
    @Autowired ConcessionMapper dealerships;
    @Autowired CaracteristiqueMapper characteristics;
    @Autowired ModeleVehiculeMapper models;
    @Autowired ExemplaireVehiculeMapper instances;
    @Autowired StockMapper stocks;
    @Autowired TransfertMapper transfers;
    @Autowired VehicleEnumMapper enums;
    @Autowired VehicleMapper vehicles;
    @Autowired ObjectMapper json;

    private final Categorie category = identified(new Categorie("SUV"));
    private final Concession origin = identified(new Concession("Tunis", "Rue A", "Tunis", "111"));
    private final Concession destination = identified(new Concession("Sfax", "Rue B", "Sfax", "222"));
    private final CreateVehicleRequest form = new CreateVehicleRequest(
            "WBA12345678901234", "X Series", "X5", "Sport", 2025, new BigDecimal("75000.50"),
            FuelType.HYBRID, BodyStyle.SUV, VehicleStatus.AVAILABLE, 99, 12, "Tunis",
            true, true, "/x5.jpg", "Fiche de démonstration",
            new VehicleSpecifications("3.0", 300, 500, "6 s", 220, "Auto", "xDrive",
                    "7 L/100 km", "Bleu", "Cuir"));

    private static <T extends EntiteUuid> T identified(T entity) {
        ReflectionTestUtils.setField(entity, "id", UUID.randomUUID());
        return entity;
    }

    @Test
    void convertsEnumsAndRejectsUnrepresentableStates() {
        for (var fuel : Carburant.values()) {
            assertThat(enums.toCarburant(enums.toFuelType(fuel))).isEqualTo(fuel);
        }
        for (var status : VehicleStatus.values()) {
            assertThat(enums.toVehicleStatus(enums.toStatut(status))).isEqualTo(status);
        }
        for (var state : List.of(StatutVehicule.LIVRE, StatutVehicule.RETIRE, StatutVehicule.EN_TRANSFERT)) {
            assertThatIllegalArgumentException().isThrownBy(() -> enums.toVehicleStatus(state));
        }
        assertThat(enums.toBodyStyle("Gran Coupé")).isEqualTo(BodyStyle.GRAN_COUPE);
        assertThatIllegalArgumentException().isThrownBy(() -> enums.toBodyStyle("Unknown"));
    }

    @Test
    void mapsAndUpdatesReferenceData() {
        var cat = categories.toEntity(new CategorieRequest("SUV", "Initiale"));
        categories.update(new CategorieRequest("Coupé", null), cat);
        assertThat(categories.toResponse(cat).name()).isEqualTo("Coupé");
        assertThat(cat.getDescription()).isNull();
        var dealer = dealerships.toEntity(new ConcessionRequest("A","Rue","Tunis","111"));
        dealerships.update(new ConcessionRequest("B","Rue B","Sfax","222"), dealer);
        var response = dealerships.toResponse(dealer);
        assertThat(response.city()).isEqualTo("Sfax");
        assertThat(response.phone()).isEqualTo("222");
        assertThat(response.address()).isEqualTo("Rue B");
    }

    @Test
    void separatesModelReplacementFromActivation() {
        var request = new ModeleVehiculeRequest(category.getId(), "X5", "V6", FuelType.PETROL,
                300, form.price(), 2025, null, "X", "Sport", "/x", List.of("b", "a"), true, false);
        var model = models.toEntity(request, category);
        assertThat(model.isActif()).isTrue();
        models.applyActivation(new UpdateActivationRequest(false), model);
        model.getGalerie().add("obsolete");
        models.replace(request, category, model);
        var result = models.toResponse(model);
        assertThat(result.active()).isFalse();
        assertThat(result.category().id()).isEqualTo(category.getId());
        assertThat(result.galleryUrls()).containsExactly("b", "a");
        assertThat(result.fuelType()).isEqualTo(FuelType.PETROL);
    }

    @Test
    void roundTripsReactFieldsWithAuthoritativeStockAndModelId() {
        var model = identified(vehicles.toModel(form, category));
        var car = identified(vehicles.toInstance(form, model, origin));
        var stock = stocks.toEntity(new UpdateStockThresholdRequest(2), model, origin);
        stock.setQuantiteDisponible(4);
        var values = vehicles.toCharacteristics(form.specifications()).stream()
                .map(v -> characteristics.toEntity(v, model)).toList();
        var result = vehicles.toResponse(car, stock, values);
        assertThat(result.id()).isEqualTo(model.getId());
        assertThat(result.stockQuantity()).isEqualTo(4);
        assertThat(result.specifications()).isEqualTo(form.specifications());
        var tree = json.valueToTree(result);
        json.valueToTree(form).fields().forEachRemaining(field -> {
            if (!field.getKey().equals("stockQuantity")) {
                assertThat(tree.get(field.getKey())).as(field.getKey()).isEqualTo(field.getValue());
            }
        });
        var comparison = vehicles.toComparison(model, values);
        assertThat(comparison.characteristics()).hasSize(7);
        assertThat(comparison.model().id()).isEqualTo(model.getId());
        assertThat(comparison.characteristics().getFirst().modelId()).isEqualTo(model.getId());
        assertThatIllegalArgumentException().isThrownBy(() -> vehicles.toResponse(car, stock, List.of()));
        assertThatIllegalArgumentException().isThrownBy(() ->
                vehicles.toResponse(car, new Stock(model, destination, 1), values));
        characteristics.update(new CaracteristiqueRequest("torqueNm", "500 Nm"), values.getFirst());
        assertThatIllegalArgumentException().isThrownBy(() -> vehicles.toResponse(car, stock, values));
    }

    @Test
    void partialUpdatePreservesOmittedFieldsAndWorkflowState() throws Exception {
        var model = vehicles.toModel(form, category);
        var car = vehicles.toInstance(form, model, origin);
        car.setStatut(StatutVehicule.RESERVE);
        var change = json.readValue("""
                {"mileageKm":0,"featured":false,"isNewArrival":false,"status":"SOLD",
                 "stockQuantity":35,"locationCenter":"Sfax","price":41000}
                """, UpdateVehicleRequest.class);
        vehicles.patchModel(change, model);
        vehicles.patchInstance(change, car);
        assertThat(model.getPrixBase()).isEqualByComparingTo("41000");
        assertThat(model.getPuissance()).isEqualTo(300);
        assertThat(model.isEnVedette()).isFalse();
        assertThat(model.isNouveaute()).isFalse();
        assertThat(car.getKilometrage()).isZero();
        assertThat(car.getVin()).isEqualTo(form.vin());
        assertThat(car.getCouleur()).isEqualTo("Bleu");
        assertThat(car.getStatut()).isEqualTo(StatutVehicule.RESERVE);
        assertThat(car.getConcession()).isSameAs(origin);
    }

    @Test
    void mapsPhysicalVehicleStockAndTransferWithoutBypassingBusinessRules() {
        var model = identified(vehicles.toModel(form, category));
        var car = identified(instances.toEntity(new CreateExemplaireRequest(model.getId(),
                origin.getId(), form.vin(), "Gris", 12), model, origin));
        instances.update(new UpdateExemplaireRequest(form.vin(), "Vert", 23), car);
        assertThat(instances.toResponse(car).status()).isEqualTo(StatutVehicule.DISPONIBLE);
        assertThat(instances.toResponse(car).exteriorColor()).isEqualTo("Vert");
        var stock = new Stock(model, origin, 0);
        stock.setQuantiteDisponible(3);
        stocks.updateThreshold(new UpdateStockThresholdRequest(3), stock);
        assertThat(stocks.toResponse(stock).lowStock()).isTrue();
        assertThat(stock.getQuantiteDisponible()).isEqualTo(3);
        var request = new CreateTransfertRequest(car.getId(), origin.getId(), destination.getId());
        var result = transfers.toResponse(transfers.toEntity(request, car, origin, destination));
        assertThat(result.status()).isEqualTo(StatutTransfert.DEMANDE);
        assertThat(result.originId()).isEqualTo(origin.getId());
        assertThat(result.destinationId()).isEqualTo(destination.getId());
        assertThat(result.instanceId()).isEqualTo(car.getId());
        assertThatIllegalArgumentException().isThrownBy(() ->
                transfers.toEntity(request, car, destination, origin));
        car.setStatut(StatutVehicule.EN_TRANSFERT);
        car.setConcession(null);
        assertThat(instances.toResponse(car).dealershipId()).isNull();
    }
}
