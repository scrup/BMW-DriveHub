package com.bmw.catalogue.mapper;

import com.bmw.catalogue.dto.request.ModeleVehiculeRequest;
import com.bmw.catalogue.dto.request.UpdateActivationRequest;
import com.bmw.catalogue.dto.response.ModeleVehiculeResponse;
import com.bmw.catalogue.entity.Categorie;
import com.bmw.catalogue.entity.ModeleVehicule;
import org.mapstruct.BeanMapping;
import org.mapstruct.InheritConfiguration;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(config = CatalogueMapperConfig.class, uses = {CategorieMapper.class, VehicleEnumMapper.class})
public interface ModeleVehiculeMapper {
    @Mapping(target = "categorie", source = "categorie")
    @Mapping(target = "nom", source = "request.model")
    @Mapping(target = "motorisation", source = "request.engine")
    @Mapping(target = "carburant", source = "request.fuelType")
    @Mapping(target = "puissance", source = "request.horsepower")
    @Mapping(target = "prixBase", source = "request.price")
    @Mapping(target = "anneeModele", source = "request.year")
    @Mapping(target = "description", source = "request.description")
    @Mapping(target = "serie", source = "request.series")
    @Mapping(target = "finition", source = "request.trim")
    @Mapping(target = "imageUrl", source = "request.imageUrl")
    @Mapping(target = "galerie", source = "request.galleryUrls")
    @Mapping(target = "enVedette", source = "request.featured")
    @Mapping(target = "nouveaute", source = "request.isNewArrival")
    @Mapping(target = "actif", ignore = true)
    ModeleVehicule toEntity(ModeleVehiculeRequest request, Categorie categorie);

    @InheritConfiguration(name = "toEntity")
    void replace(ModeleVehiculeRequest request, Categorie categorie, @MappingTarget ModeleVehicule target);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "actif", source = "active")
    void applyActivation(UpdateActivationRequest request, @MappingTarget ModeleVehicule target);

    @Mapping(target = "category", source = "categorie")
    @Mapping(target = "model", source = "nom")
    @Mapping(target = "engine", source = "motorisation")
    @Mapping(target = "fuelType", source = "carburant")
    @Mapping(target = "horsepower", source = "puissance")
    @Mapping(target = "price", source = "prixBase")
    @Mapping(target = "year", source = "anneeModele")
    @Mapping(target = "series", source = "serie")
    @Mapping(target = "trim", source = "finition")
    @Mapping(target = "galleryUrls", source = "galerie")
    @Mapping(target = "featured", source = "enVedette")
    @Mapping(target = "isNewArrival", source = "nouveaute")
    @Mapping(target = "active", source = "actif")
    ModeleVehiculeResponse toResponse(ModeleVehicule entity);
}
