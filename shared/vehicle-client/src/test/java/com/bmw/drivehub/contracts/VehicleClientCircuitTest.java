package com.bmw.drivehub.contracts;

import com.sun.net.httpserver.HttpServer;
import feign.FeignException;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static io.github.resilience4j.circuitbreaker.CircuitBreaker.State.*;
import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;

@SpringBootTest(classes=ClientTestApp.class,webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
        "spring.config.import=classpath:application-example.yml",
        "spring.application.name=vehicle-breaker-check",
        "eureka.client.enabled=false",
        "spring.cloud.loadbalancer.cache.enabled=false"
})
class VehicleClientCircuitTest {
    private static final UUID ID=UUID.randomUUID();
    private static final AtomicInteger calls=new AtomicInteger();
    private static final AtomicInteger response=new AtomicInteger(200);
    private static final byte[] BODY=("{\"id\":\""+ID+"\",\"model\":\"Test\",\"status\":\"AVAILABLE\",\"stockQuantity\":1}")
            .getBytes(StandardCharsets.UTF_8);
    private static HttpServer server;
    private static final java.util.concurrent.ExecutorService workers=Executors.newVirtualThreadPerTaskExecutor();
    @Autowired VehicleClient client;
    @Autowired CircuitBreakerRegistry breakers;

    @DynamicPropertySource
    static void setup(DynamicPropertyRegistry props) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.setExecutor(workers);
        server.createContext("/api/v1/vehicles/"+ID, exchange -> {
            try (exchange) {
                calls.incrementAndGet();
                int status=response.get();
                if (status==0) {
                    try { Thread.sleep(8000); }
                    catch (InterruptedException cancelled) { Thread.currentThread().interrupt(); }
                    return;
                }
                exchange.getResponseHeaders().set("Content-Type","application/json");
                exchange.sendResponseHeaders(status,BODY.length);
                exchange.getResponseBody().write(BODY);
            }
        });
        server.start();
        props.add("spring.cloud.discovery.client.simple.instances.vehicle-catalogue-service[0].uri",
                () -> "http://127.0.0.1:"+server.getAddress().getPort());
    }

    @AfterAll static void close() {
        if (server!=null) server.stop(0);
        workers.shutdownNow();
    }

    @Test void failureBudgetAndRecovery() {
        assertThat(client.vehicle(ID).id()).isEqualTo(ID);
        CircuitBreaker breaker=breakers.getAllCircuitBreakers().stream()
                .filter(b -> b.getMetrics().getNumberOfSuccessfulCalls()==1).findFirst().orElseThrow();
        List<CircuitBreaker.State> states=new CopyOnWriteArrayList<>();
        breaker.getEventPublisher().onStateTransition(e -> states.add(e.getStateTransition().getToState()));
        response.set(404);
        assertThatThrownBy(() -> client.vehicle(ID)).hasRootCauseInstanceOf(FeignException.NotFound.class);
        assertThat(breaker.getMetrics().getNumberOfFailedCalls()).isZero();
        response.set(0);
        long begin=System.nanoTime();
        assertThatThrownBy(() -> client.vehicle(ID)).hasRootCauseInstanceOf(SocketTimeoutException.class);
        long elapsed=Duration.ofNanos(System.nanoTime()-begin).toMillis();
        System.out.println("Read timeout ms: "+elapsed);
        assertThat(elapsed).isBetween(3200L,5700L);
        assertThat(calls.get()).isEqualTo(3);
        assertThat(breaker.getMetrics().getNumberOfFailedCalls()).isOne();
        response.set(503);
        for(int i=0;i<8;i++) {
            assertThat(breaker.getState()).isEqualTo(CLOSED);
            assertThatThrownBy(() -> client.vehicle(ID)).hasRootCauseInstanceOf(FeignException.ServiceUnavailable.class);
        }
        assertThat(breaker.getState()).isEqualTo(OPEN);
        int before=calls.get();
        response.set(200);
        assertThatThrownBy(() -> client.vehicle(ID)).hasRootCauseInstanceOf(CallNotPermittedException.class);
        assertThat(calls.get()).isEqualTo(before);
        await().atMost(Duration.ofSeconds(26)).pollInterval(Duration.ofMillis(250)).until(() -> {
            try { return client.vehicle(ID).id().equals(ID); }
            catch (RuntimeException ex) {
                assertThat(ex).hasRootCauseInstanceOf(CallNotPermittedException.class);
                return false;
            }
        });
        int probes=breaker.getCircuitBreakerConfig().getPermittedNumberOfCallsInHalfOpenState();
        for(int i=1;i<probes;i++) assertThat(client.vehicle(ID).stockQuantity()).isOne();
        assertThat(states).containsExactly(OPEN,HALF_OPEN,CLOSED);
        assertThat(breaker.getState()).isEqualTo(CLOSED);
        assertThat(calls.get()).isEqualTo(before+probes);
        System.out.println("Circuit test "+states+" with "+probes+" successful recovery probes");
    }
}
