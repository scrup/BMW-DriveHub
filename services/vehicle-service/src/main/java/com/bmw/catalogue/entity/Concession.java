package com.bmw.catalogue.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "concessions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Concession extends EntiteUuid {
    @Setter
    @NotBlank
    @Column(name = "nom", nullable = false, length = 150)
    private String nom;

    @Setter
    @NotBlank
    @Column(name = "adresse", nullable = false, length = 255)
    private String adresse;

    @Setter
    @NotBlank
    @Column(name = "ville", nullable = false, length = 100)
    private String ville;

    @Setter
    @NotBlank
    @Column(name = "telephone", nullable = false, length = 30)
    private String telephone;

    public Concession(String nom, String adresse, String ville, String telephone) {
        this.nom = nom;
        this.adresse = adresse;
        this.ville = ville;
        this.telephone = telephone;
    }
}
