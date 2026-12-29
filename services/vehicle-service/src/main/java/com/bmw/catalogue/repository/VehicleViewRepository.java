package com.bmw.catalogue.repository;

import com.bmw.catalogue.dto.request.VehicleFilterRequest;
import com.bmw.catalogue.entity.*;
import com.bmw.catalogue.enums.Carburant;
import com.bmw.catalogue.enums.StatutVehicule;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Repository;

import java.util.*;

@Repository
@Profile("!bootstrap")
@RequiredArgsConstructor
public class VehicleViewRepository {
    private final EntityManager em;

    public record View(ExemplaireVehicule vehicle, Stock stock) {}

    public List<Concession> dealerships(String name) {
        return em.createQuery("select d from Concession d where lower(d.nom) = lower(:name)", Concession.class)
                .setParameter("name", name.strip()).setMaxResults(2).getResultList();
    }

    public Optional<ModeleVehicule> lockModel(UUID id) {
        return Optional.ofNullable(em.find(ModeleVehicule.class, id, LockModeType.PESSIMISTIC_WRITE));
    }

    public List<UUID> instanceIds(UUID modelId, String vin) {
        if (vin != null) {
            return em.createQuery("select e.id from ExemplaireVehicule e where e.modele.id = :id and e.vin = :vin", UUID.class)
                    .setParameter("id", modelId).setParameter("vin", vin).getResultList();
        }
        return em.createQuery("select e.id from ExemplaireVehicule e where e.modele.id = :id", UUID.class)
                .setParameter("id", modelId).setMaxResults(2).getResultList();
    }

    public Page<String> selectVins(VehicleFilterRequest filter, Collection<UUID> modelIds, List<UUID> categories,
                                   Set<StatutVehicule> statuses, Carburant fuel, Set<String> requiredKeys) {
        var page = PageRequest.of(filter.page() - 1, filter.pageSize());
        if (categories.isEmpty() || statuses.isEmpty()) return Page.empty(page);

        var params = new HashMap<String, Object>();
        params.put("categories", categories);
        params.put("statuses", statuses);
        params.put("keys", requiredKeys);
        params.put("keyCount", (long) requiredKeys.size());
        var where = new StringBuilder("""
                from ModeleVehicule m join ExemplaireVehicule e on e.modele = m
                join Stock s on s.modele = m and s.concession = e.concession
                where m.actif = true and m.categorie.id in :categories and e.statut in :statuses
                and (select count(c) from Caracteristique c
                     where c.modele = m and c.nom in :keys) = :keyCount
                """);
        if (!modelIds.isEmpty()) {
            where.append(" and m.id in :ids");
            params.put("ids", modelIds);
        }
        if (filter.dealershipId() != null) {
            where.append(" and e.concession.id = :dealer");
            params.put("dealer", filter.dealershipId());
        }
        if (fuel != null) {
            where.append(" and m.carburant = :fuel");
            params.put("fuel", fuel);
        }
        if (filter.year() != null) {
            where.append(" and m.anneeModele = :year");
            params.put("year", filter.year());
        }
        if (filter.minPrice() != null) {
            where.append(" and m.prixBase >= :minPrice");
            params.put("minPrice", filter.minPrice());
        }
        if (filter.maxPrice() != null) {
            where.append(" and m.prixBase <= :maxPrice");
            params.put("maxPrice", filter.maxPrice());
        }
        if (filter.minPower() != null) {
            where.append(" and m.puissance >= :minPower");
            params.put("minPower", filter.minPower());
        }
        if (filter.maxPower() != null) {
            where.append(" and m.puissance <= :maxPower");
            params.put("maxPower", filter.maxPower());
        }
        if (filter.search() != null && !filter.search().isBlank()) {
            String[] terms = filter.search().strip().toLowerCase(Locale.ROOT).split("\\s+");
            for (int i = 0; i < terms.length; i++) {
                String key = "term" + i;
                where.append("""
                         and locate(:%s, lower(concat(coalesce(m.serie, ''), ' ', m.nom, ' ',
                             coalesce(m.finition, ''), ' ', e.vin))) > 0
                        """.formatted(key));
                params.put(key, terms[i]);
            }
        }

        String order = switch (filter.sortBy()) {
            case "price_asc" -> "m.prixBase asc";
            case "price_desc" -> "m.prixBase desc";
            case "year_desc" -> "m.anneeModele desc";
            case "model_asc" -> "m.nom asc";
            case null -> "m.enVedette desc";
            default -> throw new IllegalArgumentException("Tri inconnu");
        };
        var count = em.createQuery("select count(distinct m.id) " + where, Long.class);
        params.forEach(count::setParameter);
        long total = count.getSingleResult();
        if (page.getOffset() >= total) return new PageImpl<>(List.of(), page, total);

        var query = em.createQuery("""
                select coalesce(min(case when e.statut = com.bmw.catalogue.enums.StatutVehicule.DISPONIBLE
                                      then e.vin else null end), min(e.vin))
                """ + where + " group by m.id order by " + order + ", m.id", String.class);
        params.forEach(query::setParameter);
        var vins = query.setFirstResult(Math.toIntExact(page.getOffset())).setMaxResults(page.getPageSize())
                .getResultList();
        return new PageImpl<>(vins, page, total);
    }

    public Map<String, View> loadViews(Collection<String> vins) {
        if (vins.isEmpty()) return Map.of();
        var rows = em.createQuery("""
                select e, s from ExemplaireVehicule e
                join fetch e.modele m join fetch m.categorie join fetch e.concession
                left join fetch m.galerie
                join Stock s on s.modele = m and s.concession = e.concession
                where e.vin in :vins
                """, Object[].class).setParameter("vins", vins).getResultList();
        var result = new HashMap<String, View>();
        for (Object[] row : rows) {
            var vehicle = (ExemplaireVehicule) row[0];
            result.put(vehicle.getVin(), new View(vehicle, (Stock) row[1]));
        }
        return result;
    }
}
