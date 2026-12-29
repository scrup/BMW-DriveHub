package com.bmw.gateway;

import java.net.URI;
import java.util.Map;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.ReactiveLoadBalancerClientFilter;
import org.springframework.cloud.gateway.support.ServerWebExchangeUtils;
import org.springframework.http.HttpStatus;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@SpringBootApplication
@RestController
public class DriveHubGateway {
    private static final String DIRECTORY = "lb://user-management-service";

    // The shared registry must never redirect the administrator's JWT to another machine.
    private static final GatewayFilter LOCAL_DIRECTORY = (exchange, chain) -> {
        URI resolved = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR);
        if (resolved == null || !"http".equals(resolved.getScheme())
                || !"127.0.0.1".equals(resolved.getHost())) {
            exchange.getResponse().setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
            return exchange.getResponse().setComplete();
        }
        return chain.filter(exchange);
    };
    private static final int AFTER_DISCOVERY = ReactiveLoadBalancerClientFilter.LOAD_BALANCER_CLIENT_FILTER_ORDER + 1;

    public static void main(String[] args) {
        SpringApplication.run(DriveHubGateway.class, args);
    }

    @GetMapping("/health")
    public Map<String,String> health() {
        return Map.of("status", "ok", "service", "drivehub-gateway");
    }

    @Bean
    RouteLocator routes(RouteLocatorBuilder builder) {
        return builder.routes()
            .route("catalogue-openapi", r -> r.path("/v3/api-docs/vehicle-catalogue").and().method("GET")
                .filters(f -> f.setPath("/v3/api-docs").removeRequestHeader("Authorization")
                    .removeRequestHeader("Accept-Encoding").setRequestHeader("Accept","application/json")
                    .modifyResponseBody(com.fasterxml.jackson.databind.node.ObjectNode.class,
                        com.fasterxml.jackson.databind.node.ObjectNode.class, GatewayDocs::rewrite))
                .uri("lb://vehicle-catalogue-service"))
            .route("directory-openapi", r -> r.path("/v3/api-docs/user-management").and().method("GET")
                .filters(f -> f.setPath("/v3/api-docs").removeRequestHeader("Authorization")
                    .filter(LOCAL_DIRECTORY, AFTER_DISCOVERY)
                    .removeRequestHeader("Accept-Encoding").setRequestHeader("Accept","application/json")
                    .modifyResponseBody(com.fasterxml.jackson.databind.node.ObjectNode.class,
                        com.fasterxml.jackson.databind.node.ObjectNode.class, GatewayDocs::rewrite))
                .uri(DIRECTORY))
            .route("catalogue", r -> r.path("/api/v1/vehicles/**", "/api/v1/models/**",
                    "/api/v1/categories/**", "/api/v1/dealerships/**", "/api/v1/stocks/**",
                    "/api/v1/instances/**", "/api/v1/transfers/**", "/api/v1/characteristics/**")
                .filters(f -> f.removeRequestHeader("Authorization")
                    .dedupeResponseHeader("Access-Control-Allow-Origin Access-Control-Allow-Credentials", "RETAIN_FIRST")
                    .setResponseHeader("X-DriveHub-Route", "catalogue-eureka"))
                .uri("lb://vehicle-catalogue-service"))
            .route("directory-health", r -> r.path("/health/user-management")
                .filters(f -> f.setPath("/health").removeRequestHeader("Authorization")
                    .filter(LOCAL_DIRECTORY, AFTER_DISCOVERY)
                    .setResponseHeader("X-DriveHub-Route", "directory-eureka"))
                .uri(DIRECTORY))
            .route("directory", r -> r.path("/api/admin/users/**")
                .filters(f -> f.filter(LOCAL_DIRECTORY, AFTER_DISCOVERY)
                    .setResponseHeader("X-DriveHub-Route", "directory-eureka")
                    .dedupeResponseHeader("Access-Control-Allow-Origin Access-Control-Allow-Credentials", "RETAIN_FIRST"))
                .uri(DIRECTORY))
            // Keep remote proxy credentials, ownership checks and network policy in Node during migration.
            .route("team", r -> r.path("/api/admin/supervision", "/api/v1/events/**",
                    "/api/v1/reservations-orders/**", "/api/maintenance/**", "/api/campaigns/**",
                    "/api/offers", "/api/admin/offers/**", "/api/loyalty/tiers",
                    "/api/admin/loyalty/tiers", "/api/users/**")
                .filters(f -> f.setResponseHeader("X-DriveHub-Route", "team-proxy")
                    .dedupeResponseHeader("Access-Control-Allow-Origin Access-Control-Allow-Credentials", "RETAIN_FIRST"))
                .uri("http://127.0.0.1:18080"))
            .build();
    }

    @Bean
    org.springframework.cloud.gateway.filter.GlobalFilter stripCallerIdentity() {
        return (exchange, chain) -> chain.filter(exchange.mutate().request(request -> request.headers(h -> {
            // CORS has already been checked by the Spring Security chain.
            h.remove("Origin");
            h.remove("Cookie");
            h.remove("X-Internal-Auth-Secret");
            h.remove("X-Authenticated-Client-Id");
            h.remove("X-Authenticated-Role");
        })).build());
    }
}
