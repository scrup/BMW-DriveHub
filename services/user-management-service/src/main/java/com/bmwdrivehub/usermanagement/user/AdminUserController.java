package com.bmwdrivehub.usermanagement.user;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Users", description = "Annuaire Keycloak du realm car-platform. Rôle ADMIN requis.")
@Validated
@RestController
public class AdminUserController {

    private final KeycloakUserService keycloakUserService;

    public AdminUserController(KeycloakUserService keycloakUserService) {
        this.keycloakUserService = keycloakUserService;
    }

    @Operation(summary = "Rechercher les utilisateurs", description = "Pagination par décalage first et limite max de 1 à 100.")
    @GetMapping("/api/admin/users")
    public List<KeycloakUserResponse> listUsers(
            @RequestParam(required = false) @Size(max = 100) String search,
            @RequestParam(defaultValue = "0") @Min(0) int first,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int max) {
        return keycloakUserService.listUsers(search, first, max);
    }

    @Operation(summary = "Créer un utilisateur", description = "Le mot de passe temporaire doit contenir au moins 8 caractères.")
    @ApiResponse(responseCode = "201", description = "Utilisateur créé", useReturnTypeSchema = true)
    @PostMapping("/api/admin/users")
    public ResponseEntity<KeycloakUserResponse> createUser(@Valid @RequestBody KeycloakUserInput input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(keycloakUserService.createUser(input));
    }

    @Operation(summary = "Modifier un utilisateur", description = "Utiliser l’identifiant Keycloak. Omettre password pour conserver le mot de passe.")
    @PutMapping("/api/admin/users/{id}")
    public KeycloakUserResponse updateUser(
            @PathVariable String id,
            @Valid @RequestBody KeycloakUserInput input) {
        return keycloakUserService.updateUser(id, input);
    }

    @Operation(summary = "Supprimer définitivement un utilisateur")
    @ApiResponse(responseCode = "204", description = "Utilisateur supprimé")
    @DeleteMapping("/api/admin/users/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable String id) {
        keycloakUserService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }
}
