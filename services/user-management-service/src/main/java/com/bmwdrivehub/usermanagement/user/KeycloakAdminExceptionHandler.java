package com.bmwdrivehub.usermanagement.user;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

@RestControllerAdvice
public class KeycloakAdminExceptionHandler {

    private static final Logger logger = LoggerFactory.getLogger(KeycloakAdminExceptionHandler.class);

    @ExceptionHandler(DirectoryNotConfiguredException.class)
    public ResponseEntity<ProblemDetail> directoryNotConfigured(DirectoryNotConfiguredException exception) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "The user directory service account is not configured.");
        problem.setProperty("code", "DIRECTORY_NOT_CONFIGURED");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(problem);
    }

    @ExceptionHandler({RestClientException.class, KeycloakAdminException.class})
    public ResponseEntity<ProblemDetail> handleKeycloakFailure(RuntimeException exception) {
        String detail = "The identity provider request failed.";
        if (exception instanceof KeycloakAdminException adminException) {
            logger.error("{}", adminException.getMessage());
            detail = adminException.getMessage();
        } else if (exception instanceof RestClientResponseException responseException) {
            int upstreamStatus = responseException.getStatusCode().value();
            logger.error("Keycloak returned HTTP {} to the User Management service.", upstreamStatus);
            detail = "Keycloak rejected the User Management service request (HTTP " + upstreamStatus + ").";
        } else {
            logger.error("User Management could not complete its Keycloak Admin API request ({})",
                    exception.getClass().getSimpleName());
        }
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_GATEWAY,
                detail);
        problem.setTitle("Keycloak request failed");
        return ResponseEntity.status(HttpStatus.BAD_GATEWAY).body(problem);
    }
}
