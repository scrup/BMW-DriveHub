package com.bmw.catalogue;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
public class VehicleCatalogueApplication {
    public static void main(String[] args) {
        SpringApplication.run(VehicleCatalogueApplication.class, args);
    }
}
