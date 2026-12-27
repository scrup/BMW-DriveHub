package com.bmw.catalogue.mapper;

import com.bmw.catalogue.dto.request.ConcessionRequest;
import com.bmw.catalogue.dto.response.ConcessionResponse;
import com.bmw.catalogue.entity.Concession;
import org.mapstruct.InheritConfiguration;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(config = CatalogueMapperConfig.class)
public interface ConcessionMapper {
    @Mapping(target = "nom", source = "name")
    @Mapping(target = "adresse", source = "address")
    @Mapping(target = "ville", source = "city")
    @Mapping(target = "telephone", source = "phone")
    Concession toEntity(ConcessionRequest request);

    @InheritConfiguration(name = "toEntity")
    void update(ConcessionRequest request, @MappingTarget Concession target);

    @Mapping(target = "name", source = "nom")
    @Mapping(target = "address", source = "adresse")
    @Mapping(target = "city", source = "ville")
    @Mapping(target = "phone", source = "telephone")
    ConcessionResponse toResponse(Concession entity);
}
