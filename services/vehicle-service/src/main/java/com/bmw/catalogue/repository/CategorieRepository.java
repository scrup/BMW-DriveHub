package com.bmw.catalogue.repository;

import com.bmw.catalogue.entity.Categorie;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface CategorieRepository extends JpaRepository<Categorie, UUID> {

    boolean existsByNom(String nom);

    boolean existsByNomAndIdNot(String nom, UUID id);
}
