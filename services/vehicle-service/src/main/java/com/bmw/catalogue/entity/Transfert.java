package com.bmw.catalogue.entity;

import com.bmw.catalogue.enums.StatutTransfert;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "transferts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Transfert extends EntiteUuid {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "exemplaire_id", nullable = false)
    private ExemplaireVehicule exemplaire;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "origine_id", nullable = false)
    private Concession origine;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "destination_id", nullable = false)
    private Concession destination;

    @CreationTimestamp
    @Column(name = "date_demande", nullable = false, updatable = false)
    private Instant dateDemande;

    @Setter
    @Column(name = "date_expedition")
    private Instant dateExpedition;

    @Setter
    @Column(name = "date_reception")
    private Instant dateReception;

    @Setter
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatutTransfert statut = StatutTransfert.DEMANDE;

    @Version
    private long version;

    @AssertTrue(message = "Les concessions de départ et d'arrivée doivent être distinctes")
    public boolean isTrajetValide() {
        return origine != null && destination != null && origine != destination
                && (origine.getId() == null || !origine.getId().equals(destination.getId()));
    }

    public Transfert(ExemplaireVehicule exemplaire, Concession origine, Concession destination) {
        this.exemplaire = exemplaire;
        this.origine = origine;
        this.destination = destination;
    }
}
