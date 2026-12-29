package com.bmwdrivehub.usermanagement.user;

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

@Validated
@RestController
public class AdminUserController {

    private final KeycloakUserService keycloakUserService;

    public AdminUserController(KeycloakUserService keycloakUserService) {
        this.keycloakUserService = keycloakUserService;
    }

    @GetMapping("/api/admin/users")
    public List<KeycloakUserResponse> listUsers(
            @RequestParam(required = false) @Size(max = 100) String search,
            @RequestParam(defaultValue = "0") @Min(0) int first,
            @RequestParam(defaultValue = "50") @Min(1) @Max(100) int max) {
        return keycloakUserService.listUsers(search, first, max);
    }

    @PostMapping("/api/admin/users")
    public ResponseEntity<KeycloakUserResponse> createUser(@Valid @RequestBody KeycloakUserInput input) {
        return ResponseEntity.status(HttpStatus.CREATED).body(keycloakUserService.createUser(input));
    }

    @PutMapping("/api/admin/users/{id}")
    public KeycloakUserResponse updateUser(
            @PathVariable String id,
            @Valid @RequestBody KeycloakUserInput input) {
        return keycloakUserService.updateUser(id, input);
    }

    @DeleteMapping("/api/admin/users/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable String id) {
        keycloakUserService.deleteUser(id);
        return ResponseEntity.noContent().build();
    }
}
