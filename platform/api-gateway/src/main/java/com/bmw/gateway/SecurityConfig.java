package com.bmw.gateway;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import reactor.core.publisher.Mono;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.context.NoOpServerSecurityContextRepository;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;
import static org.springframework.http.HttpMethod.*;

@Configuration
class SecurityConfig {
    @Bean
    ReactiveJwtDecoder decoder(
            @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}") String issuer,
            @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}") String keys,
            @Value("${spring.security.oauth2.resourceserver.jwt.audiences}") String audience) {
        NimbusReactiveJwtDecoder decoder = NimbusReactiveJwtDecoder.withJwkSetUri(keys).build();
        OAuth2TokenValidator<Jwt> claims = jwt ->
            jwt.getAudience() != null && jwt.getAudience().contains(audience)
                && jwt.getSubject() != null && !jwt.getSubject().isBlank()
                && jwt.getIssuedAt() != null && jwt.getExpiresAt() != null
                ? OAuth2TokenValidatorResult.success()
                : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
            JwtValidators.createDefaultWithIssuer(issuer), claims));
        return decoder;
    }

    @Bean
    SecurityWebFilterChain security(ServerHttpSecurity http) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of("http://localhost:3000", "http://127.0.0.1:3000"));
        cors.setAllowedMethods(List.of("GET","HEAD","POST","PUT","PATCH","DELETE","OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization","Content-Type","Accept"));
        UrlBasedCorsConfigurationSource sources = new UrlBasedCorsConfigurationSource();
        sources.registerCorsConfiguration("/**", cors);
        return http
            .securityContextRepository(NoOpServerSecurityContextRepository.getInstance())
            .csrf(ServerHttpSecurity.CsrfSpec::disable)
            .cors(c -> c.configurationSource(sources))
            .authorizeExchange(auth -> auth
                .pathMatchers("/internal/**").denyAll()
                .pathMatchers("/health/peers/**").hasRole("ADMIN")
                .pathMatchers(GET, "/swagger-ui.html", "/swagger-ui/index.html", "/swagger-ui/init.js",
                    "/webjars/swagger-ui/*/swagger-ui.css", "/webjars/swagger-ui/*/swagger-ui-bundle.js",
                    "/webjars/swagger-ui/*/swagger-ui-standalone-preset.js",
                    "/v3/api-docs/swagger-config", "/v3/api-docs/vehicle-catalogue",
                    "/v3/api-docs/user-management", "/v3/api-docs/fidelity",
                    "/v3/api-docs/reservation", "/v3/api-docs/reclamation", "/v3/api-docs/maintenance").permitAll()
                .pathMatchers(GET, "/health", "/health/user-management", "/api/v1/vehicles", "/api/v1/vehicles/*",
                    "/api/v1/categories", "/api/v1/dealerships", "/api/v1/models/*/stocks",
                    "/api/v1/events", "/api/v1/events/*").permitAll()
                .pathMatchers(POST, "/api/v1/vehicles/compare").permitAll()
                .pathMatchers("/api/v1/vehicles/**", "/api/v1/models/**", "/api/v1/categories/**",
                    "/api/v1/dealerships/**", "/api/v1/stocks/**", "/api/v1/instances/**",
                    "/api/v1/transfers/**", "/api/v1/characteristics/**", "/api/admin/**",
                    "/api/campaigns/**").hasRole("ADMIN")
                .anyExchange().authenticated())
            .oauth2ResourceServer(server -> server.jwt(jwt -> jwt.jwtAuthenticationConverter(token -> {
                var realm = token.getClaims().get("realm_access");
                var authorities = realm instanceof Map<?,?> access && access.get("roles") instanceof List<?> roles && roles.contains("ADMIN")
                    ? AuthorityUtils.createAuthorityList("ROLE_ADMIN")
                    : AuthorityUtils.NO_AUTHORITIES;
                return Mono.just(new JwtAuthenticationToken(token, authorities));
            })))
            .build();
    }
}
