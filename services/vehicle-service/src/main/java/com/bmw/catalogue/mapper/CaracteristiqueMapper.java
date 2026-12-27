package com.bmw.catalogue.mapper;

import com.bmw.catalogue.dto.request.CaracteristiqueRequest;
import com.bmw.catalogue.dto.response.CaracteristiqueResponse;
import com.bmw.catalogue.entity.Caracteristique;
import com.bmw.catalogue.entity.ModeleVehicule;

import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(config = CatalogueMapperConfig.class)
public interface CaracteristiqueMapper {
    @Mapping(target = "nom", source = "request.name")
    @Mapping(target = "valeur", source = "request.value")
    @Mapping(target = "modele", source = "modele")
    Caracteristique toEntity(CaracteristiqueRequest request, ModeleVehicule modele);

    @Mapping(target = "nom", source = "name")
    @Mapping(target = "valeur", source = "value")
    void update(CaracteristiqueRequest request, @MappingTarget Caracteristique target);

    @Mapping(target = "modelId", source = "modele.id")
    @Mapping(target = "name", source = "nom")
    @Mapping(target = "value", source = "valeur")
    CaracteristiqueResponse toResponse(Caracteristique entity);

    List<CaracteristiqueResponse> toResponses(List<Caracteristique> entities);
}
