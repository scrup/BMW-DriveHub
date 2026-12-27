package com.bmw.catalogue.repository;

import com.bmw.catalogue.entity.Stock;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface StockRepository extends JpaRepository<Stock, UUID> {

    @Modifying(flushAutomatically = true)
    @Query(value = """
            insert into catalogue.stocks (id, modele_id, concession_id)
            values (gen_random_uuid(), :modelId, :dealershipId)
            on conflict (modele_id, concession_id) do nothing
            """, nativeQuery = true)
    void createIfAbsent(@Param("modelId") UUID modelId, @Param("dealershipId") UUID dealershipId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Stock s where s.id = :id")
    Optional<Stock> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = "modele")
    Page<Stock> findByConcession_Id(UUID concessionId, Pageable pageable);

    @EntityGraph(attributePaths = "concession")
    Page<Stock> findByModele_Id(UUID modeleId, Pageable pageable);

    Optional<Stock> findByModele_IdAndConcession_Id(UUID modeleId, UUID concessionId);

    @EntityGraph(attributePaths = {"modele", "concession"})
    @Query("select s from Stock s where s.quantiteDisponible <= s.seuilAlerte")
    Page<Stock> findLowStocks(Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select s from Stock s
            where s.modele.id = :modeleId and s.concession.id = :concessionId
            """)
    Optional<Stock> findForUpdate(@Param("modeleId") UUID modeleId,
                                  @Param("concessionId") UUID concessionId);
}
