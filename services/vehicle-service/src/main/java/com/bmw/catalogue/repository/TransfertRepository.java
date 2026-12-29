package com.bmw.catalogue.repository;

import com.bmw.catalogue.entity.Transfert;
import com.bmw.catalogue.enums.StatutTransfert;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface TransfertRepository extends JpaRepository<Transfert, UUID> {

    Page<Transfert> findByExemplaire_Id(UUID exemplaireId, Pageable pageable);

    Page<Transfert> findByOrigine_Id(UUID origineId, Pageable pageable);

    Page<Transfert> findByDestination_Id(UUID destinationId, Pageable pageable);

    Page<Transfert> findByStatut(StatutTransfert statut, Pageable pageable);

    // Même périmètre que l'index unique partiel uk_transferts_actif (V6).
    @Query("""
            select t from Transfert t
            where t.exemplaire.id = :exemplaireId
              and t.statut in (com.bmw.catalogue.enums.StatutTransfert.DEMANDE,
                               com.bmw.catalogue.enums.StatutTransfert.EXPEDIE)
            """)
    Optional<Transfert> findActiveByExemplaireId(@Param("exemplaireId") UUID exemplaireId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Transfert t where t.id = :id")
    Optional<Transfert> findByIdForUpdate(@Param("id") UUID id);
}
