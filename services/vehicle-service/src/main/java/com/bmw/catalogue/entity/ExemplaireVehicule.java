package com.bmw.catalogue.entity;

import com.bmw.catalogue.enums.StatutVehicule;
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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.Locale;

@Entity
@Table(name = "exemplaires_vehicules")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ExemplaireVehicule extends EntiteUuid {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "modele_id", nullable = false)
    private ModeleVehicule modele;

    // Une voiture en transit peut se trouver entre deux concessions.
    @Setter
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "concession_id")
    private Concession concession;

    @NotNull
    @Pattern(regexp = "[A-HJ-NPR-Z0-9]{17}")
    @Column(nullable = false, unique = true, length = 17)
    private String vin;

    @Setter
    @NotBlank
    @Column(name = "couleur", nullable = false, length = 100)
    private String couleur;

    @Setter
    @PositiveOrZero
    @Column(nullable = false)
    private int kilometrage;

    @Setter
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StatutVehicule statut = StatutVehicule.DISPONIBLE;

    @Version
    private long version;

    public ExemplaireVehicule(ModeleVehicule modele, Concession concession, String vin,
                              String couleur, int kilometrage) {
        this.modele = modele;
        this.concession = concession;
        setVin(vin);
        this.couleur = couleur;
        this.kilometrage = kilometrage;
    }

    @AssertTrue(message = "Une concession est obligatoire hors transfert")
    public boolean isLocalisationValide() {
        return concession != null || statut == StatutVehicule.EN_TRANSFERT;
    }

    public void setVin(String vin) {
        this.vin = vin == null ? null : vin.strip().toUpperCase(Locale.ROOT);
    }
}
