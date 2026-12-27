package com.bmw.catalogue.mapper;

import com.bmw.catalogue.dto.BodyStyle;
import com.bmw.catalogue.dto.FuelType;
import com.bmw.catalogue.dto.VehicleStatus;
import com.bmw.catalogue.enums.Carburant;
import com.bmw.catalogue.enums.StatutVehicule;

import java.text.Normalizer;
import java.util.Locale;
import org.mapstruct.InheritInverseConfiguration;
import org.mapstruct.Mapper;
import org.mapstruct.MappingConstants;
import org.mapstruct.Named;
import org.mapstruct.ValueMapping;

@Mapper(config = CatalogueMapperConfig.class)
public interface VehicleEnumMapper {
    @ValueMapping(source = "ESSENCE", target = "PETROL")
    @ValueMapping(source = "HYBRIDE", target = "HYBRID")
    @ValueMapping(source = "ELECTRIQUE", target = "ELECTRIC")
    FuelType toFuelType(Carburant value);

    @InheritInverseConfiguration(name = "toFuelType")
    Carburant toCarburant(FuelType value);

    @ValueMapping(source = "AVAILABLE", target = "DISPONIBLE")
    @ValueMapping(source = "RESERVED", target = "RESERVE")
    @ValueMapping(source = "IN_MAINTENANCE", target = "EN_MAINTENANCE")
    @ValueMapping(source = "SOLD", target = "VENDU")
    StatutVehicule toStatut(VehicleStatus value);

    @InheritInverseConfiguration(name = "toStatut")
    @ValueMapping(source = "LIVRE", target = MappingConstants.THROW_EXCEPTION)
    @ValueMapping(source = "RETIRE", target = MappingConstants.THROW_EXCEPTION)
    @ValueMapping(source = "EN_TRANSFERT", target = MappingConstants.THROW_EXCEPTION)
    VehicleStatus toVehicleStatus(StatutVehicule value);

    @Named("bodyStyle")
    default BodyStyle toBodyStyle(String name) {
        if (name == null) return null;
        String code = Normalizer.normalize(name.strip(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "").replaceAll("[\\s-]+", "_").toUpperCase(Locale.ROOT);
        return BodyStyle.valueOf(code);
    }
}
