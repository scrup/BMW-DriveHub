package com.bmw.catalogue.repository;

import com.bmw.catalogue.entity.ExemplaireVehicule;
import com.bmw.catalogue.enums.StatutVehicule;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface ExemplaireVehiculeRepository extends JpaRepository<ExemplaireVehicule, UUID> {

    // Le VIN fourni doit être normalisé comme dans ExemplaireVehicule.setVin.
    Optional<ExemplaireVehicule> findByVin(String vin);

    boolean existsByVin(String vin);

    boolean existsByVinAndIdNot(String vin, UUID id);

    @EntityGraph(attributePaths = "concession")
    Page<ExemplaireVehicule> findByModele_Id(UUID modeleId, Pageable pageable);

    Page<ExemplaireVehicule> findByModele_IdAndStatut(
            UUID modeleId, StatutVehicule statut, Pageable pageable);

    long countByModele_IdAndConcession_IdAndStatut(
            UUID modeleId, UUID concessionId, StatutVehicule statut);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from ExemplaireVehicule e where e.id = :id")
    Optional<ExemplaireVehicule> findByIdForUpdate(@Param("id") UUID id);
}
