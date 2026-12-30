package com.bmw.catalogue.service;

import com.bmw.catalogue.exception.BusinessConflictException;
import com.bmw.catalogue.exception.ResourceNotFoundException;
import java.util.UUID;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Profile("!bootstrap")
public class StockHoldService {
    public enum Action { HOLD, RELEASE, CONFIRM }
    public record Receipt(UUID reservationId, UUID instanceId, String state) {}
    private record Car(UUID model, UUID dealer, String status) {}
    private final JdbcTemplate db;
    private final StockService stocks;

    public StockHoldService(JdbcTemplate db, StockService stocks) {
        this.db = db;
        this.stocks = stocks;
    }

    private BusinessConflictException conflict() {
        return new BusinessConflictException("STOCK_CONFLICT", "Exemplaire ou réservation incompatible");
    }

    @Transactional(readOnly = true)
    public java.util.List<UUID> available(UUID model, UUID dealer) {
        return db.queryForList("select id from catalogue.exemplaires_vehicules where modele_id=? and concession_id=? and statut='DISPONIBLE' order by id", UUID.class,model,dealer);
    }

    @Transactional
    public Receipt apply(UUID reservation, UUID instance, Action action) {
        // Serialize retries across replicas, including the first insert for an unknown UUID.
        db.query("select pg_advisory_xact_lock(?)", rs -> { return null; },
                reservation.getMostSignificantBits() ^ reservation.getLeastSignificantBits());
        var prior = db.query("select instance_id,state from catalogue.stock_holds where reservation_id=?",
                (rs,i) -> new Receipt(reservation, rs.getObject(1,UUID.class), rs.getString(2)), reservation)
                .stream().findFirst().orElse(null);
        String next = switch (action) {
            case HOLD -> "HELD";
            case RELEASE -> "RELEASED";
            case CONFIRM -> "CONFIRMED";
        };
        if (prior != null) {
            if (!instance.equals(prior.instanceId())) throw conflict();
            if (next.equals(prior.state())) return prior;
            if (!"HELD".equals(prior.state())) throw conflict();
        } else if (action != Action.HOLD) {
            throw new ResourceNotFoundException("Réservation", reservation);
        }

        var car = db.query("select modele_id, concession_id, statut from catalogue.exemplaires_vehicules where id=? for update",
                (rs,i) -> new Car(rs.getObject(1,UUID.class),rs.getObject(2,UUID.class),rs.getString(3)),instance)
                .stream().findFirst().orElseThrow(() -> new ResourceNotFoundException("Exemplaire",instance));
        if (!(action == Action.HOLD ? "DISPONIBLE" : "RESERVE").equals(car.status())) throw conflict();
        if (prior != null) {
            db.update("update catalogue.stock_holds set state=?,updated_at=now() where reservation_id=?", next,reservation);
        }
        String status = switch (action) {
            case HOLD -> "RESERVE";
            case RELEASE -> "DISPONIBLE";
            case CONFIRM -> "VENDU";
        };
        db.update("update catalogue.exemplaires_vehicules set statut=?,version=version+1 where id=?",status,instance);
        if (prior == null) {
            db.update("insert into catalogue.stock_holds(reservation_id,instance_id,state) values (?,?,?)",reservation,instance,next);
        }
        stocks.synchronize(car.model(),car.dealer());
        return new Receipt(reservation,instance,next);
    }
}
