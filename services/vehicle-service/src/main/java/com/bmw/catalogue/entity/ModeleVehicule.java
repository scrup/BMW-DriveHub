package com.bmw.catalogue.entity;

import com.bmw.catalogue.enums.Carburant;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "modeles_vehicules")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ModeleVehicule extends EntiteUuid {
    @Setter
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "categorie_id", nullable = false)
    private Categorie categorie;

    @Setter
    @NotBlank
    @Column(name = "nom", nullable = false, length = 150)
    private String nom;

    @Setter
    @NotBlank
    @Column(name = "motorisation", nullable = false, length = 150)
    private String motorisation;

    @Setter
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private Carburant carburant;

    @Setter
    @Positive
    @Column(nullable = false)
    private int puissance;

    @Setter
    @NotNull
    @Positive
    @Digits(integer = 13, fraction = 2)
    @Column(name = "prix_base", nullable = false, precision = 15, scale = 2)
    private BigDecimal prixBase;

    @Setter
    @Positive
    @Column(name = "annee_modele", nullable = false)
    private int anneeModele;

    @Setter
    @Column(columnDefinition = "text")
    private String description;

    @Setter
    @Column(nullable = false)
    private boolean actif = true;

    @Setter
    @Column(length = 100)
    private String serie;

    @Setter
    @Column(length = 150)
    private String finition;

    @Setter
    @Column(name = "image_url", columnDefinition = "text")
    private String imageUrl;

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "modele_images", joinColumns = @JoinColumn(name = "modele_id"))
    @OrderColumn(name = "position_image")
    @Column(name = "url", nullable = false, columnDefinition = "text")
    private List<@NotBlank String> galerie = new ArrayList<>();

    @Setter
    @Column(name = "en_vedette", nullable = false)
    private boolean enVedette;

    @Setter
    @Column(nullable = false)
    private boolean nouveaute;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public ModeleVehicule(Categorie categorie, String nom, String motorisation,
                          Carburant carburant, int puissance, BigDecimal prixBase, int anneeModele) {
        this.categorie = categorie;
        this.nom = nom;
        this.motorisation = motorisation;
        this.carburant = carburant;
        this.puissance = puissance;
        this.prixBase = prixBase;
        this.anneeModele = anneeModele;
    }
}
