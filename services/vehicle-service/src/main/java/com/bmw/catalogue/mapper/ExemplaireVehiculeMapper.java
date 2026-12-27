package com.bmw.catalogue.mapper;

import com.bmw.catalogue.dto.request.CreateExemplaireRequest;
import com.bmw.catalogue.dto.request.UpdateExemplaireRequest;
import com.bmw.catalogue.dto.response.ExemplaireResponse;
import com.bmw.catalogue.entity.Concession;
import com.bmw.catalogue.entity.ExemplaireVehicule;
import com.bmw.catalogue.entity.ModeleVehicule;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(config = CatalogueMapperConfig.class)
public interface ExemplaireVehiculeMapper {
    @Mapping(target = "modele", source = "modele")
    @Mapping(target = "concession", source = "concession")
    @Mapping(target = "couleur", source = "request.exteriorColor")
    @Mapping(target = "kilometrage", source = "request.mileageKm")
    @Mapping(target = "vin", source = "request.vin")
    @Mapping(target = "statut", ignore = true)
    ExemplaireVehicule toEntity(CreateExemplaireRequest request, ModeleVehicule modele, Concession concession);

    @Mapping(target = "couleur", source = "exteriorColor")
    @Mapping(target = "kilometrage", source = "mileageKm")
    @Mapping(target = "concession", ignore = true)
    @Mapping(target = "statut", ignore = true)
    void update(UpdateExemplaireRequest request, @MappingTarget ExemplaireVehicule target);

    @Mapping(target = "modelId", source = "modele.id")
    @Mapping(target = "dealershipId", source = "concession.id")
    @Mapping(target = "exteriorColor", source = "couleur")
    @Mapping(target = "mileageKm", source = "kilometrage")
    @Mapping(target = "status", source = "statut")
    ExemplaireResponse toResponse(ExemplaireVehicule entity);
}
