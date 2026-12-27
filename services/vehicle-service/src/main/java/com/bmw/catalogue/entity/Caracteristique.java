package com.bmw.catalogue.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.validation.constraints.NotBlank;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "caracteristiques", uniqueConstraints =
        @UniqueConstraint(name = "uk_caracteristiques", columnNames = {"modele_id", "nom"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Caracteristique extends EntiteUuid {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "modele_id", nullable = false)
    private ModeleVehicule modele;

    @Setter
    @NotBlank
    @Column(name = "nom", nullable = false, length = 100)
    private String nom;

    @Setter
    @NotBlank
    @Column(name = "valeur", nullable = false, length = 255)
    private String valeur;

    public Caracteristique(ModeleVehicule modele, String nom, String valeur) {
        this.modele = modele;
        this.nom = nom;
        this.valeur = valeur;
    }
}
