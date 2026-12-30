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

@org.springframework.cloud.loadbalancer.annotation.LoadBalancerClients({
    @org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient(name="maintenance-service",configuration=TeamRoutes.ApplicationDiscovery.class),
    @org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient(name="fidelity-campaign-service",configuration=TeamRoutes.ApplicationDiscovery.class),
    @org.springframework.cloud.loadbalancer.annotation.LoadBalancerClient(name="reclamation-service",configuration=TeamRoutes.ApplicationDiscovery.class)
})
@SpringBootApplication
@RestController
public class DriveHubGateway {
    private static final String DIRECTORY = "lb://user-management-service";

    // The shared registry must never redirect the administrator's JWT to another machine.
    static GatewayFilter pinned(String host, int port) {
        return (exchange, chain) -> {
            URI resolved = exchange.getAttribute(ServerWebExchangeUtils.GATEWAY_REQUEST_URL_ATTR);
            if (resolved == null || !"http".equals(resolved.getScheme())
                    || !host.equals(resolved.getHost()) || port != resolved.getPort()) {
                exchange.getResponse().setStatusCode(HttpStatus.SERVICE_UNAVAILABLE);
                return reactor.core.publisher.Mono.empty();
            }
            return chain.filter(exchange);
        };
    }
    static final int AFTER_DISCOVERY = ReactiveLoadBalancerClientFilter.LOAD_BALANCER_CLIENT_FILTER_ORDER + 1;

    public static void main(String[] args) {
        SpringApplication.run(DriveHubGateway.class, args);
    }

    @GetMapping("/health")
    public Map<String,String> health() {
        return Map.of("status", "ok", "service", "drivehub-gateway");
    }

    @Bean
    RouteLocator routes(RouteLocatorBuilder builder, org.springframework.core.env.Environment env) {
        boolean docker = env.matchesProfiles("docker");
        String catalogueHost = docker ? env.getProperty("drivehub.catalogue.host","") : "";
        var directory = pinned(docker ? "users" : "127.0.0.1",env.getProperty("drivehub.directory-port",Integer.class,8082));
        var routes = builder.routes();
        // Discovery smoke tests only. Never expose arbitrary registered paths or credentials.
        Map.of("maintenance-service",8084,"event-service",18084,"reservation-order-service",3001,
                "fidelity-campaign-service",3006,"reclamation-service",0).forEach((id,defaultPort) -> {
            String prefix = "drivehub.probes." + id;
            String host = env.getProperty(prefix + ".host","");
            int port = defaultPort == 0 ? env.getProperty(prefix + ".port", Integer.class,0) : defaultPort;
            if (host.isBlank() || port < 1 || port > 65535) return;
            String path = env.getProperty(prefix + ".path", port == 8084 || port == 18084 ? "/actuator/health" : "/health");
            if (!java.util.Set.of("/actuator/health","/health").contains(path)) throw new IllegalArgumentException(prefix);
            routes.route("probe-" + id, r -> r.path("/health/peers/" + id).and().method("GET")
                .filters(f -> f.setPath(path).filter(pinned(host,port), AFTER_DISCOVERY)
                    .filter((exchange, chain) -> {
                        var headers = exchange.getRequest().getHeaders();
                        if (exchange.getRequest().getURI().getRawQuery() != null
                                || headers.getContentLength() > 0 || headers.containsKey("Transfer-Encoding")) {
                            exchange.getResponse().setStatusCode(HttpStatus.BAD_REQUEST);
                            return exchange.getResponse().setComplete();
                        }
                        var req = exchange.getRequest().mutate().headers(h -> {
                            var target = h.getFirst("Host");
                            h.clear();
                            if (target != null) h.set("Host",target);
                            h.set("Accept","application/json");
                        }).build();
                        return chain.filter(exchange.mutate().request(req).build());
                    }).removeResponseHeader("Set-Cookie").removeResponseHeader("Location"))
                .uri("lb://" + id));
        });
        TeamRoutes.register(routes,env);
        return routes
            .route("catalogue-openapi", r -> r.path("/v3/api-docs/vehicle-catalogue").and().method("GET")
                .filters(f -> f.setPath("/v3/api-docs").removeRequestHeader("Authorization")
                    .removeRequestHeader("Accept-Encoding").setRequestHeader("Accept","application/json")
                    .modifyResponseBody(com.fasterxml.jackson.databind.node.ObjectNode.class,
                        com.fasterxml.jackson.databind.node.ObjectNode.class, GatewayDocs::rewrite))
                .uri("lb://vehicle-catalogue-service"))
            .route("directory-openapi", r -> r.path("/v3/api-docs/user-management").and().method("GET")
                .filters(f -> f.setPath("/v3/api-docs").removeRequestHeader("Authorization")
                    .filter(directory, AFTER_DISCOVERY)
                    .removeRequestHeader("Accept-Encoding").setRequestHeader("Accept","application/json")
                    .modifyResponseBody(com.fasterxml.jackson.databind.node.ObjectNode.class,
                        com.fasterxml.jackson.databind.node.ObjectNode.class, GatewayDocs::rewrite))
                .uri(DIRECTORY))
            .route("catalogue", r -> r.path("/api/v1/vehicles/**", "/api/v1/models/**",
                    "/api/v1/categories/**", "/api/v1/dealerships/**", "/api/v1/stocks/**",
                    "/api/v1/instances/**", "/api/v1/transfers/**", "/api/v1/characteristics/**")
                .filters(f -> (catalogueHost.isBlank() ? f.removeRequestHeader("Authorization")
                    : f.filter(pinned(catalogueHost,8083), AFTER_DISCOVERY))
                    .dedupeResponseHeader("Access-Control-Allow-Origin Access-Control-Allow-Credentials", "RETAIN_FIRST")
                    .setResponseHeader("X-DriveHub-Route", "catalogue-eureka"))
                .uri("lb://vehicle-catalogue-service"))
            .route("directory-health", r -> r.path("/health/user-management")
                .filters(f -> f.setPath("/health").removeRequestHeader("Authorization")
                    .filter(directory, AFTER_DISCOVERY)
                    .setResponseHeader("X-DriveHub-Route", "directory-eureka"))
                .uri(DIRECTORY))
            .route("directory", r -> r.path("/api/admin/users/**")
                .filters(f -> f.filter(directory, AFTER_DISCOVERY)
                    .setResponseHeader("X-DriveHub-Route", "directory-eureka")
                    .dedupeResponseHeader("Access-Control-Allow-Origin Access-Control-Allow-Credentials", "RETAIN_FIRST"))
                .uri(DIRECTORY))
            // Keep remote proxy credentials, ownership checks and network policy in Node during migration.
            .route("team", r -> r.path("/api/admin/supervision", "/api/v1/events/**",
                    "/api/v1/reclamations/**", "/api/v1/reservations-orders/**", "/api/maintenance/**", "/api/campaigns/**",
                    "/api/offers", "/api/admin/offers/**", "/api/loyalty/tiers",
                    "/api/admin/loyalty/tiers", "/api/users/**")
                .filters(f -> f.setResponseHeader("X-DriveHub-Route", "team-proxy")
                    .dedupeResponseHeader("Access-Control-Allow-Origin Access-Control-Allow-Credentials", "RETAIN_FIRST"))
                .uri(docker ? "http://node:18080" : "http://127.0.0.1:18080"))
            .build();
    }

    @Bean
    StripIdentity stripCallerIdentity() { return new StripIdentity(); }

    static final class StripIdentity implements org.springframework.cloud.gateway.filter.GlobalFilter, org.springframework.core.Ordered {
        public int getOrder() { return -10; }
        public reactor.core.publisher.Mono<Void> filter(org.springframework.web.server.ServerWebExchange exchange,
                org.springframework.cloud.gateway.filter.GatewayFilterChain chain) {
            return chain.filter(exchange.mutate().request(request -> request.headers(h -> {
            // CORS has already been checked by the Spring Security chain.
            h.remove("Origin");
            h.remove("X-Stock-Key");
            h.remove("Cookie");
            h.remove("X-Internal-Auth-Secret");
            h.remove("X-Authenticated-Client-Id");
            h.remove("X-Authenticated-Role");
        })).build());
        }
    }
}
