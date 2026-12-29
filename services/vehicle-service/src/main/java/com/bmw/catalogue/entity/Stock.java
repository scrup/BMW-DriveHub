package com.bmw.catalogue.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;

@Entity
@Table(name = "stocks", uniqueConstraints =
        @UniqueConstraint(name = "uk_stocks", columnNames = {"modele_id", "concession_id"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Stock extends EntiteUuid {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "modele_id", nullable = false)
    private ModeleVehicule modele;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "concession_id", nullable = false)
    private Concession concession;

    @Setter
    @PositiveOrZero
    @Column(name = "quantite_disponible", nullable = false)
    private int quantiteDisponible;

    @Setter
    @PositiveOrZero
    @Column(name = "seuil_alerte", nullable = false)
    private int seuilAlerte;

    @UpdateTimestamp
    @Column(name = "date_mise_a_jour", nullable = false)
    private Instant dateMiseAJour;

    @Version
    private long version;

    public Stock(ModeleVehicule modele, Concession concession, int seuilAlerte) {
        this.modele = modele;
        this.concession = concession;
        this.seuilAlerte = seuilAlerte;
    }
}
