package com.bmw.catalogue.mapper;

import com.bmw.catalogue.dto.VehicleSpecifications;
import com.bmw.catalogue.dto.request.CaracteristiqueRequest;
import com.bmw.catalogue.dto.request.CreateVehicleRequest;
import com.bmw.catalogue.dto.request.UpdateVehicleRequest;
import com.bmw.catalogue.dto.response.VehicleComparisonResponse;
import com.bmw.catalogue.dto.response.VehicleResponse;
import com.bmw.catalogue.entity.Caracteristique;
import com.bmw.catalogue.entity.Categorie;
import com.bmw.catalogue.entity.Concession;
import com.bmw.catalogue.entity.EntiteUuid;
import com.bmw.catalogue.entity.ExemplaireVehicule;
import com.bmw.catalogue.entity.ModeleVehicule;
import com.bmw.catalogue.entity.Stock;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.NullValuePropertyMappingStrategy;

@Mapper(config = CatalogueMapperConfig.class,
        uses = {VehicleEnumMapper.class, ModeleVehiculeMapper.class, CaracteristiqueMapper.class})
public abstract class VehicleMapper {
    // La fiche est identifiée par le modèle. Le service choisit l'exemplaire à présenter.
    public VehicleResponse toResponse(ExemplaireVehicule vehicle, Stock stock,
                                      List<Caracteristique> characteristics) {
        ModeleVehicule model = vehicle.getModele();
        if (vehicle.getConcession() == null || !same(vehicle.getConcession(), stock.getConcession())
                || !same(model, stock.getModele())) {
            throw new IllegalArgumentException("Stock incompatible avec cet exemplaire");
        }
        return assemble(model, vehicle, stock.getQuantiteDisponible(),
                specifications(model, vehicle, characteristics));
    }

    @Mapping(target = "id", source = "m.id")
    @Mapping(target = "vin", source = "e.vin")
    @Mapping(target = "series", source = "m.serie", defaultValue = "")
    @Mapping(target = "model", source = "m.nom")
    @Mapping(target = "trim", source = "m.finition", defaultValue = "")
    @Mapping(target = "year", source = "m.anneeModele")
    @Mapping(target = "price", source = "m.prixBase")
    @Mapping(target = "fuelType", source = "m.carburant")
    @Mapping(target = "status", source = "e.statut")
    @Mapping(target = "stockQuantity", source = "quantity")
    @Mapping(target = "mileageKm", source = "e.kilometrage")
    @Mapping(target = "locationCenter", source = "e.concession.nom")
    @Mapping(target = "featured", source = "m.enVedette")
    @Mapping(target = "isNewArrival", source = "m.nouveaute")
    @Mapping(target = "imageUrl", source = "m.imageUrl", defaultValue = "")
    @Mapping(target = "description", source = "m.description", defaultValue = "")
    @Mapping(target = "specifications", source = "specs")
    @Mapping(target = "galleryUrls", source = "m.galerie")
    @Mapping(target = "createdAt", source = "m.createdAt")
    @Mapping(target = "updatedAt", source = "m.updatedAt")
    @Mapping(target = "bodyStyle", source = "m.categorie.nom", qualifiedByName = "bodyStyle")
    protected abstract VehicleResponse assemble(ModeleVehicule m, ExemplaireVehicule e,
                                                 int quantity, VehicleSpecifications specs);

    public VehicleComparisonResponse toComparison(ModeleVehicule model, List<Caracteristique> values) {
        values.forEach(value -> checkOwner(model, value));
        return compare(model, values);
    }

    @Mapping(target = "model", source = "model")
    @Mapping(target = "characteristics", source = "values")
    protected abstract VehicleComparisonResponse compare(ModeleVehicule model, List<Caracteristique> values);

    @Mapping(target = "nom", source = "request.model")
    @Mapping(target = "motorisation", source = "request.specifications.engine")
    @Mapping(target = "carburant", source = "request.fuelType")
    @Mapping(target = "puissance", source = "request.specifications.horsepower")
    @Mapping(target = "prixBase", source = "request.price")
    @Mapping(target = "anneeModele", source = "request.year")
    @Mapping(target = "description", source = "request.description")
    @Mapping(target = "serie", source = "request.series")
    @Mapping(target = "finition", source = "request.trim")
    @Mapping(target = "imageUrl", source = "request.imageUrl")
    @Mapping(target = "enVedette", source = "request.featured")
    @Mapping(target = "nouveaute", source = "request.isNewArrival")
    @Mapping(target = "categorie", source = "categorie")
    @Mapping(target = "actif", ignore = true)
    @Mapping(target = "galerie", ignore = true)
    public abstract ModeleVehicule toModel(CreateVehicleRequest request, Categorie categorie);

    @Mapping(target = "vin", source = "request.vin")
    @Mapping(target = "couleur", source = "request.specifications.exteriorColor")
    @Mapping(target = "kilometrage", source = "request.mileageKm")
    @Mapping(target = "modele", source = "modele")
    @Mapping(target = "concession", source = "concession")
    @Mapping(target = "statut", ignore = true)
    public abstract ExemplaireVehicule toInstance(CreateVehicleRequest request,
                                                  ModeleVehicule modele, Concession concession);

    // Les changements de catégorie, de statut, de stock et de concession sont traités séparément.
    @BeanMapping(ignoreByDefault = true, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "nom", source = "request.model")
    @Mapping(target = "motorisation", source = "request.specifications.engine")
    @Mapping(target = "carburant", source = "request.fuelType")
    @Mapping(target = "puissance", source = "request.specifications.horsepower")
    @Mapping(target = "prixBase", source = "request.price")
    @Mapping(target = "anneeModele", source = "request.year")
    @Mapping(target = "description", source = "request.description")
    @Mapping(target = "serie", source = "request.series")
    @Mapping(target = "finition", source = "request.trim")
    @Mapping(target = "imageUrl", source = "request.imageUrl")
    @Mapping(target = "enVedette", source = "request.featured")
    @Mapping(target = "nouveaute", source = "request.isNewArrival")
    public abstract void patchModel(UpdateVehicleRequest request, @MappingTarget ModeleVehicule target);

    @BeanMapping(ignoreByDefault = true, nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
    @Mapping(target = "vin", source = "request.vin")
    @Mapping(target = "couleur", source = "request.specifications.exteriorColor")
    @Mapping(target = "kilometrage", source = "request.mileageKm")
    public abstract void patchInstance(UpdateVehicleRequest request, @MappingTarget ExemplaireVehicule target);

    // Clés stables pour les valeurs du formulaire. Le service fera la mise à jour par nom.
    public List<CaracteristiqueRequest> toCharacteristics(VehicleSpecifications specs) {
        return List.of(
                new CaracteristiqueRequest("torqueNm", specs.torqueNm().toString()),
                new CaracteristiqueRequest("acceleration0To100", specs.acceleration0To100()),
                new CaracteristiqueRequest("topSpeedKmh", specs.topSpeedKmh().toString()),
                new CaracteristiqueRequest("transmission", specs.transmission()),
                new CaracteristiqueRequest("drivetrain", specs.drivetrain()),
                new CaracteristiqueRequest("rangeOrConsumption", specs.rangeOrConsumption()),
                new CaracteristiqueRequest("interiorTrim", specs.interiorTrim()));
    }

    private static VehicleSpecifications specifications(ModeleVehicule model, ExemplaireVehicule vehicle,
                                                         List<Caracteristique> characteristics) {
        Map<String, String> data = new HashMap<>();
        for (Caracteristique value : characteristics) {
            checkOwner(model, value);
            if (data.putIfAbsent(value.getNom(), value.getValeur()) != null) {
                throw new IllegalArgumentException("Caractéristique en double : " + value.getNom());
            }
        }
        return new VehicleSpecifications(model.getMotorisation(), model.getPuissance(),
                number(data, "torqueNm"), required(data, "acceleration0To100"), number(data, "topSpeedKmh"),
                required(data, "transmission"), required(data, "drivetrain"),
                required(data, "rangeOrConsumption"), vehicle.getCouleur(), required(data, "interiorTrim"));
    }

    private static String required(Map<String, String> data, String key) {
        String value = data.get(key);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Caractéristique manquante : " + key);
        }
        return value;
    }

    private static int number(Map<String, String> data, String key) {
        String value = required(data, key);
        try {
            int result = Integer.parseInt(value);
            if (result > 0) return result;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Entier attendu pour " + key, ex);
        }
        throw new IllegalArgumentException("Valeur positive attendue pour " + key);
    }

    private static void checkOwner(ModeleVehicule model, Caracteristique value) {
        if (!same(model, value.getModele())) {
            throw new IllegalArgumentException("Caractéristique rattachée à un autre modèle");
        }
    }

    private static boolean same(EntiteUuid left, EntiteUuid right) {
        return left == right || (left.getId() != null && left.getId().equals(right.getId()));
    }
}
