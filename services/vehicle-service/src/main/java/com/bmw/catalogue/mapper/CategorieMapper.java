package com.bmw.catalogue.mapper;

import com.bmw.catalogue.dto.request.CategorieRequest;
import com.bmw.catalogue.dto.response.CategorieResponse;
import com.bmw.catalogue.entity.Categorie;
import org.mapstruct.InheritConfiguration;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(config = CatalogueMapperConfig.class)
public interface CategorieMapper {
    @Mapping(target = "nom", source = "name")
    Categorie toEntity(CategorieRequest request);

    @InheritConfiguration(name = "toEntity")
    void update(CategorieRequest request, @MappingTarget Categorie target);

    @Mapping(target = "name", source = "nom")
    CategorieResponse toResponse(Categorie entity);
}
