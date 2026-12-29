package com.bmwdrivehub.usermanagement.user;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record KeycloakAdminToken(@JsonProperty("access_token") String accessToken) {
}
