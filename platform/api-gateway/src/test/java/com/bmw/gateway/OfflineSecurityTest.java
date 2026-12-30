package com.bmw.gateway;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.ReactiveJwtDecoder;
import org.springframework.security.web.server.WebFilterChainProxy;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

class OfflineSecurityTest {
    @Configuration
    @EnableWebFluxSecurity
    static class WebSecurity {
        @org.springframework.context.annotation.Bean
        org.springframework.security.web.server.SecurityWebFilterChain chain(ServerHttpSecurity http) {
            return new SecurityConfig().security(http);
        }
    }

    @Test void adminOnlyAndInternalDeniedEvenForAdmin() {
        try (var context = new AnnotationConfigApplicationContext()) {
            context.register(WebSecurity.class);
            context.registerBean(ReactiveJwtDecoder.class, () -> role -> Mono.just(Jwt.withTokenValue(role)
                    .header("alg","RS256").subject("test").claim("realm_access",Map.of("roles",List.of(role))).build()));
            context.refresh();
            var security = context.getBean(WebFilterChainProxy.class);
            var client = WebTestClient.bindToWebHandler(exchange -> exchange.getResponse().setComplete())
                    .webFilter(security).build();
            for (String path : List.of("/api/admin/supervision","/health/peers/event-service","/api/admin/users")) {
                client.get().uri(path).exchange().expectStatus().isUnauthorized();
                client.get().uri(path).headers(h -> h.setBearerAuth("CUSTOMER")).exchange().expectStatus().isForbidden();
                client.get().uri(path).headers(h -> h.setBearerAuth("ADMIN")).exchange().expectStatus().isOk();
            }
            client.put().uri("/internal/v1/stock-holds/test").headers(h -> h.setBearerAuth("ADMIN"))
                    .exchange().expectStatus().isForbidden();
        }
    }
}
