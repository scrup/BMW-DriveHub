package com.bmw.catalogue.repository;

import com.bmw.catalogue.entity.Concession;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface ConcessionRepository extends JpaRepository<Concession, UUID> {

    Page<Concession> findByVilleIgnoreCase(String ville, Pageable pageable);
}
