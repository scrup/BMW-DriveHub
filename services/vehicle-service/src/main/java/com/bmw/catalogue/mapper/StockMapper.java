package com.bmw.catalogue.mapper;

import com.bmw.catalogue.dto.request.UpdateStockThresholdRequest;
import com.bmw.catalogue.dto.response.StockResponse;
import com.bmw.catalogue.entity.Concession;
import com.bmw.catalogue.entity.ModeleVehicule;
import com.bmw.catalogue.entity.Stock;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

@Mapper(config = CatalogueMapperConfig.class)
public interface StockMapper {
    @Mapping(target = "modele", source = "modele")
    @Mapping(target = "concession", source = "concession")
    @Mapping(target = "seuilAlerte", source = "request.alertThreshold")
    @Mapping(target = "quantiteDisponible", ignore = true)
    Stock toEntity(UpdateStockThresholdRequest request, ModeleVehicule modele, Concession concession);

    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "seuilAlerte", source = "alertThreshold")
    void updateThreshold(UpdateStockThresholdRequest request, @MappingTarget Stock target);

    @Mapping(target = "modelId", source = "modele.id")
    @Mapping(target = "dealershipId", source = "concession.id")
    @Mapping(target = "stockQuantity", source = "quantiteDisponible")
    @Mapping(target = "alertThreshold", source = "seuilAlerte")
    @Mapping(target = "updatedAt", source = "dateMiseAJour")
    StockResponse toResponse(Stock entity);
}
