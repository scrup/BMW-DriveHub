package com.bmw.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.*;
import com.netflix.discovery.EurekaClient;
import com.netflix.appinfo.InstanceInfo;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.loadbalancer.core.ServiceInstanceListSupplier;
import org.springframework.cloud.loadbalancer.support.LoadBalancerClientFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import reactor.core.publisher.Flux;
import java.util.regex.Pattern;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

final class TeamRoutes {
    private static final String ORDERS = "/api/v1/reservations-orders";
    private static final String CLAIMS = "/api/v1/reclamations";
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final Pattern SPEC = Pattern.compile("\"swaggerDoc\"\\s*:\\s*(?=\\{)");
    private static final Set<String> SAFE_HEADERS = Set.of("host","content-length","content-type","accept");
    record Service(String slug, String id, int port, String spec, Map<String,String> paths) {
        boolean allows(String path, String method) {
            if (path.equals(WORK+"/my-requests")) return method.equals("GET");
            if (path.equals(CLAIMS+"/stream")) return false;
            return paths.entrySet().stream().anyMatch(e ->
                path.matches(e.getKey().replace("*","[a-zA-Z0-9_-]+")) &&
                Arrays.asList(e.getValue().split(" ")).contains(method));
        }
    }
    private static final String WORK = "/api/maintenance";

    private static boolean allowedWorkshopRole(String role, String method, String path) {
        if ("ADMIN".equals(role)) return true;
        if (path.equals(WORK+"/my-requests")) return method.equals("GET");
        if ("TECHNICIEN".equals(role))
            return method.equals("PATCH") && (path.endsWith("/start") || path.endsWith("/complete"));
        return method.equals("POST") || method.equals("PUT") || method.equals("DELETE")
            || (method.equals("PATCH") && path.endsWith("/cancel"));
    }

    static final List<Service> ALL = List.of(
        new Service("maintenance","maintenance-service",8084,"/v3/api-docs", Map.of(
            WORK,"GET POST", WORK+"/my-requests","GET", WORK+"/*","GET PUT DELETE",
            WORK+"/*/assign","PATCH", WORK+"/*/schedule","PATCH", WORK+"/*/start","PATCH",
            WORK+"/*/complete","PATCH", WORK+"/*/cancel","PATCH")),
        new Service("fidelity","fidelity-campaign-service",3006,"/v3/api-docs", Map.ofEntries(
            Map.entry("/api/campaigns","GET POST"), Map.entry("/api/campaigns/*","PUT DELETE"),
            Map.entry("/api/offers","GET"), Map.entry("/api/admin/offers","GET POST"),
            Map.entry("/api/admin/offers/*","PUT DELETE"), Map.entry("/api/loyalty/tiers","GET"),
            Map.entry("/api/admin/loyalty/tiers","PUT"), Map.entry("/api/users/*/onboarding","POST"),
            Map.entry("/api/users/*/loyalty-account","GET DELETE"), Map.entry("/api/users/*/coupons","GET"),
            Map.entry("/api/users/*/coupons/redeem","POST"), Map.entry("/api/users/*/notifications","GET"),
            Map.entry("/api/users/*/notifications/*/read","POST"))),
        new Service("reservation","reservation-order-service",3001,"/v3/api-docs", Map.of(
            ORDERS,"GET POST", ORDERS+"/analytics","GET", ORDERS+"/*","PUT",
            ORDERS+"/*/status","PATCH", ORDERS+"/*/pay","POST", ORDERS+"/*/cancel","POST")),
        new Service("reclamation","reclamation-service",3005,"/api-docs/swagger-ui-init.js", Map.of(
            CLAIMS,"GET POST", CLAIMS+"/*","GET", CLAIMS+"/*/status","PATCH",
            CLAIMS+"/*/replies","POST", CLAIMS+"/*/satisfaction","POST"))
    );

    // Rust and Express clients register the application name but may omit vipAddress.
    // This configuration is installed only in the named load balancer child contexts.
    static class ApplicationDiscovery {
        @Bean
        @ConditionalOnProperty(name="eureka.client.enabled", matchIfMissing=true)
        ServiceInstanceListSupplier applicationInstances(Environment env, EurekaClient registry) {
            String id=env.getRequiredProperty(LoadBalancerClientFactory.PROPERTY_NAME);
            return new ServiceInstanceListSupplier() {
                public String getServiceId() { return id; }
                public Flux<List<ServiceInstance>> get() {
                    return Flux.defer(() -> {
                        var app=registry.getApplication(id.toUpperCase(Locale.ROOT));
                        if (app==null) return Flux.just(List.<ServiceInstance>of());
                        return Flux.just(app.getInstances().stream()
                            .filter(i -> i.getStatus()==InstanceInfo.InstanceStatus.UP)
                            .<ServiceInstance>map(i -> new DefaultServiceInstance(
                                i.getInstanceId(),id,i.getIPAddr(),i.getPort(),false))
                            .toList());
                    });
                }
            };
        }
    }

    static void register(RouteLocatorBuilder.Builder routes, Environment env) {
        Set<String> secrets = new HashSet<>();
        for (var service : ALL) {
            String prefix = "drivehub.peers."+service.slug();
            String host = env.getProperty(prefix+".host","");
            int port = env.getProperty(prefix+".port",Integer.class,service.port());
            String secret = env.getProperty(prefix+".secret","");
            if (!secret.isBlank() && (host.isBlank() || !secrets.add(secret) || !secret.matches("[!-~]+")))
                throw new IllegalArgumentException("Check dedicated proxy settings for "+service.slug());
            var pin = DriveHubGateway.pinned(host,port);
            routes.route(service.slug()+"-openapi", r -> r.path("/v3/api-docs/"+service.slug()).and().method("GET")
                .filters(f -> f.setPath(service.spec()).filter(pin,DriveHubGateway.AFTER_DISCOVERY)
                    .filter((exchange, chain) -> {
                        if (exchange.getRequest().getURI().getRawQuery()!=null) return reject(exchange,HttpStatus.BAD_REQUEST);
                        var req=exchange.getRequest().mutate().headers(h -> {
                            h.clear();
                            h.set("Accept","*/*");
                        }).build();
                        return chain.filter(exchange.mutate().request(req).build());
                    }).removeResponseHeader("Set-Cookie").removeResponseHeader("Location")
                    .removeResponseHeader("ETag").setResponseHeader("Content-Type","application/json")
                    .modifyResponseBody(String.class,ObjectNode.class,(exchange,body)->document(exchange,body,service)))
                .uri("lb://"+service.id()));
            // Without the dedicated secret, keep the pre-existing Node routes.
            if (secret.isBlank()) continue;
            routes.route(service.slug()+"-business", r -> r.path(service.slug().equals("maintenance")
                    ? new String[]{WORK,WORK+"/**"} : service.paths().keySet().toArray(String[]::new))
                .filters(f -> f.filter(pin,DriveHubGateway.AFTER_DISCOVERY)
                    .filter(identity(service,secret),DriveHubGateway.AFTER_DISCOVERY+1)
                    .removeResponseHeader("Set-Cookie").removeResponseHeader("Location")
                    .setResponseHeader("X-DriveHub-Route",service.slug()+"-eureka"))
                .uri("lb://"+service.id()));
        }
    }

    private static Mono<Void> reject(ServerWebExchange ex,HttpStatus status) {
        ex.getResponse().setStatusCode(status);
        return Mono.empty();
    }

    private static GatewayFilter identity(Service service,String secret) {
        return (ex,chain) -> ex.getPrincipal().ofType(JwtAuthenticationToken.class).flatMap(jwt -> {
            var req=ex.getRequest();
            String path=req.getURI().getRawPath();
            String method=req.getMethod().name();
            if (!service.allows(path,method))
                return reject(ex,HttpStatus.NOT_FOUND);
            boolean admin=jwt.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN"));
            String sub=jwt.getToken().getSubject();
            if (!admin && (path.startsWith("/api/admin/") || path.startsWith("/api/campaigns")
                    || path.equals(ORDERS+"/analytics") || path.endsWith("/status")
                    || (path.startsWith("/api/users/") && (!path.split("/")[3].equals(sub) || method.equals("DELETE")))
                    || (path.equals(ORDERS) && method.equals("GET")
                        && !List.of(sub).equals(req.getQueryParams().get("userId")))))
                return reject(ex,HttpStatus.FORBIDDEN);
            boolean workshop = service.slug().equals("maintenance");
            var realm = jwt.getToken().getClaims().get("realm_access");
            List<?> roles = realm instanceof Map<?,?> access && access.get("roles") instanceof List<?> list
                    ? list : List.of();
            String role = admin ? "ADMIN" : workshop && roles.contains("TECHNICIEN") ? "TECHNICIEN" : "CUSTOMER";
            if (workshop) {
                if (req.getURI().getRawQuery()!=null) return reject(ex,HttpStatus.BAD_REQUEST);
                if (sub==null || !sub.matches("[!-~]+") || sub.contains(",") || sub.contains(";"))
                    return reject(ex,HttpStatus.UNAUTHORIZED);
                if (!roles.contains(role) || !allowedWorkshopRole(role,method,path))
                    return reject(ex,HttpStatus.FORBIDDEN);
            }
            var verified=req.mutate().headers(h -> {
                for (String name : List.copyOf(h.keySet())) if (!SAFE_HEADERS.contains(name.toLowerCase(Locale.ROOT))) h.remove(name);
                h.set("X-Authenticated-Client-Id",sub);
                h.set("X-Authenticated-Role",role);
                h.set("X-Internal-Auth-Secret",secret);
            }).build();
            return chain.filter(ex.mutate().request(verified).build());
        });
    }

    static Mono<ObjectNode> document(ServerWebExchange ex,String body,Service service) {
        if(body==null || (ex.getResponse().getStatusCode()!=null && !ex.getResponse().getStatusCode().is2xxSuccessful()))
            return Mono.empty();
        try {
            String json=body.stripLeading();
            if (!json.startsWith("{")) {
                var matcher=SPEC.matcher(json);
                if (!service.slug().equals("reclamation") || !matcher.find()) throw new IllegalArgumentException();
                json=json.substring(matcher.end());
            }
            var doc=(ObjectNode)JSON.readTree(json);
            var paths=(ObjectNode)doc.get("paths");
            if (!doc.has("openapi")) throw new IllegalArgumentException();
            var entries=paths.properties().iterator();
            while(entries.hasNext()){
                var entry=entries.next();
                String path=entry.getKey().replaceAll("\\{[^/{}]+\\}","id");
                var item=(ObjectNode)entry.getValue();
                var methods=new HashSet<String>();
                item.fieldNames().forEachRemaining(methods::add);
                methods.removeIf(m -> !service.allows(path,m.toUpperCase(Locale.ROOT)));
                if(methods.isEmpty()) entries.remove();
                else { methods.add("parameters"); item.retain(methods); }
            }
            if(paths.isEmpty()) throw new IllegalArgumentException();
            return GatewayDocs.rewrite(ex,doc);
        } catch(Exception invalid) {
            ex.getResponse().setStatusCode(HttpStatus.BAD_GATEWAY);
            return Mono.just(JSON.createObjectNode().put("error","Invalid upstream OpenAPI document"));
        }
    }
}
