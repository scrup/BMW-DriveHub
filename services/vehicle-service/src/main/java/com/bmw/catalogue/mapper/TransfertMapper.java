package com.bmw.catalogue.mapper;

import com.bmw.catalogue.dto.request.CreateTransfertRequest;

import com.bmw.catalogue.dto.response.TransfertResponse;
import com.bmw.catalogue.entity.Concession;
import com.bmw.catalogue.entity.ExemplaireVehicule;
import com.bmw.catalogue.entity.Transfert;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(config = CatalogueMapperConfig.class)
public interface TransfertMapper {
    default Transfert toEntity(CreateTransfertRequest request, ExemplaireVehicule exemplaire,
                               Concession origine, Concession destination) {
        if (!request.instanceId().equals(exemplaire.getId())
                || !request.originId().equals(origine.getId())
                || !request.destinationId().equals(destination.getId())) {
            throw new IllegalArgumentException("Références différentes de la demande de transfert");
        }
        return create(exemplaire, origine, destination);
    }

    // Les trois références sont résolues par le service à partir de la requête.
    @Mapping(target = "exemplaire", source = "exemplaire")
    @Mapping(target = "origine", source = "origine")
    @Mapping(target = "destination", source = "destination")
    @Mapping(target = "statut", ignore = true)
    @Mapping(target = "dateExpedition", ignore = true)
    @Mapping(target = "dateReception", ignore = true)
    Transfert create(ExemplaireVehicule exemplaire, Concession origine, Concession destination);

    @Mapping(target = "instanceId", source = "exemplaire.id")
    @Mapping(target = "originId", source = "origine.id")
    @Mapping(target = "destinationId", source = "destination.id")
    @Mapping(target = "requestedAt", source = "dateDemande")
    @Mapping(target = "shippedAt", source = "dateExpedition")
    @Mapping(target = "receivedAt", source = "dateReception")
    @Mapping(target = "status", source = "statut")
    TransfertResponse toResponse(Transfert entity);
}
