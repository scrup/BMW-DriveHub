package com.bmwdrivehub.usermanagement.user;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record KeycloakUserResponse(
        String id,
        String username,
        String firstName,
        String lastName,
        String email,
        Boolean enabled,
        String role,
        Boolean emailVerified,
        Long createdTimestamp) {
}
