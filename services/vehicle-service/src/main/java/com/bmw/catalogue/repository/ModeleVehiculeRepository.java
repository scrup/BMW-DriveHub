package com.bmw.catalogue.repository;

import com.bmw.catalogue.entity.ModeleVehicule;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ModeleVehiculeRepository extends JpaRepository<ModeleVehicule, UUID>,
        JpaSpecificationExecutor<ModeleVehicule> {

    boolean existsByCategorie_Id(UUID categorieId);

    @EntityGraph(attributePaths = {"categorie", "galerie"})
    Optional<ModeleVehicule> findByIdAndActifTrue(UUID id);

    @EntityGraph(attributePaths = "categorie")
    Page<ModeleVehicule> findByActifTrueAndNomContainingIgnoreCase(String nom, Pageable pageable);

    @EntityGraph(attributePaths = "categorie")
    List<ModeleVehicule> findByIdInAndActifTrue(Collection<UUID> ids);
}
