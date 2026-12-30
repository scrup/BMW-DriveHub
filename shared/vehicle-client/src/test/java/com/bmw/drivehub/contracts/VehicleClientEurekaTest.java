package com.bmw.drivehub.contracts;

import java.util.UUID;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;

@Configuration(proxyBeanMethods=false)
@EnableAutoConfiguration
@EnableFeignClients(clients=VehicleClient.class)
class ClientTestApp {}

@SpringBootTest(classes=ClientTestApp.class,webEnvironment=SpringBootTest.WebEnvironment.NONE,properties={
        "spring.config.import=classpath:application-example.yml",
        "spring.application.name=vehicle-read-check",
        "SERVICE_IP=127.0.0.1",
        "EUREKA_SERVER_URL=http://127.0.0.1:8761/eureka/",
        "eureka.client.register-with-eureka=false"
})
@EnabledIfSystemProperty(named="vehicle.live",matches="true")
class VehicleClientEurekaTest {
    @Autowired VehicleClient client;
    @Autowired DiscoveryClient registry;

    @Test void compareDiscoveredReadsToLocalCatalogue() {
        var instances = registry.getInstances("vehicle-catalogue-service");
        assertThat(instances).hasSize(1);
        var instance = instances.getFirst();
        assertThat(instance.getPort()).isEqualTo(8083);
        assertThat(instance.getHost()).isEqualTo(System.getProperty("vehicle.host","127.0.0.1"));
        var direct = RestClient.create("http://127.0.0.1:8083/api/v1");
        var rows = direct.get().uri("/vehicles?pageSize=10").retrieve().body(JsonNode.class).path("items");
        assertThat(rows.size()).isPositive();
        int checked=0;
        for (var row : rows) {
            UUID id = UUID.fromString(row.get("id").asText());
            var expected = direct.get().uri("/vehicles/{id}",id).retrieve().body(VehicleClient.Vehicle.class);
            assertThat(client.vehicle(id)).isEqualTo(expected);
            var stocks = direct.get().uri("/models/{id}/stocks?page=1&pageSize=10",id)
                    .retrieve().body(JsonNode.class);
            var actual = client.stocks(id,1,10);
            assertThat(actual.total()).isEqualTo(stocks.get("total").asLong());
            assertThat(actual.items()).hasSize(stocks.get("items").size());
            for (int i=0; i<actual.items().size(); i++) {
                var stock = stocks.get("items").get(i);
                assertThat(actual.items().get(i)).isEqualTo(new VehicleClient.Stock(id,
                        UUID.fromString(stock.get("dealershipId").asText()),
                        stock.get("stockQuantity").asInt(),stock.get("alertThreshold").asInt()));
                checked++;
            }
        }
        assertThat(checked).isPositive();
        System.out.printf("Verified via Eureka: %d model reads and %d stock rows via %s%n",
                rows.size(),checked,instance.getUri());
    }
}
