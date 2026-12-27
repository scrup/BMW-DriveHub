package com.bmw.catalogue.repository;

import com.bmw.catalogue.entity.Caracteristique;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface CaracteristiqueRepository extends JpaRepository<Caracteristique, UUID> {

    Page<Caracteristique> findByModele_Id(UUID modeleId, Pageable pageable);

    boolean existsByModele_IdAndNom(UUID modeleId, String nom);

    boolean existsByModele_IdAndNomAndIdNot(UUID modeleId, String nom, UUID id);

    List<Caracteristique> findByModele_IdInOrderByNomAsc(Collection<UUID> modeleIds);
}
