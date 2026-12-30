package com.bmw.gateway;

import java.net.ConnectException;
import java.net.UnknownHostException;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/** A stopped container can remain in Eureka's cached registry until the next refresh. */
@Component
@Profile("docker")
final class DockerUpstreamAvailability implements GlobalFilter, Ordered {
    @Override
    public int getOrder() {
        return -2;
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return chain.filter(exchange).onErrorResume(
                error -> error instanceof ConnectException || error instanceof UnknownHostException,
                error -> {
                    var response = exchange.getResponse();
                    if (!response.setStatusCode(HttpStatus.SERVICE_UNAVAILABLE)) {
                        return Mono.error(error);
                    }
                    return response.setComplete();
                });
    }
}
