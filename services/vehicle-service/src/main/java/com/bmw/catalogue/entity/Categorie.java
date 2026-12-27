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
@Table(name = "categories")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Categorie extends EntiteUuid {
    @Setter
    @NotBlank
    @Column(nullable = false, unique = true, length = 100)
    private String nom;

    @Setter
    @Column(columnDefinition = "text")
    private String description;

    public Categorie(String nom) {
        this.nom = nom;
    }
}
