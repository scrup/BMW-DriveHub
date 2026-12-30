package com.bmw.catalogue.controller;

import com.bmw.catalogue.service.StockHoldService;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!bootstrap")
@RequestMapping("/internal/v1/stock-holds")
public class StockHoldController {
    private final StockHoldService service;
    private final String key;

    public StockHoldController(StockHoldService service, @Value("${VEHICLE_RESERVATION_SECRET:}") String key) {
        this.service = service;
        this.key = key;
    }

    private boolean authorized(String token) {
        return key.strip().length() >= 32 && MessageDigest.isEqual(key.getBytes(StandardCharsets.UTF_8),
                token.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/available/{model}/{dealer}")
    public ResponseEntity<?> available(@RequestHeader(value="X-Stock-Key", defaultValue="") String token,
            @PathVariable UUID model, @PathVariable UUID dealer) {
        if (!authorized(token)) return ResponseEntity.status(401).build();
        return ResponseEntity.ok(service.available(model,dealer));
    }

    @PutMapping("/{reservation}/instances/{instance}/{action}")
    public ResponseEntity<?> apply(@RequestHeader(value="X-Stock-Key", defaultValue="") String token,
            @PathVariable UUID reservation, @PathVariable UUID instance, @PathVariable StockHoldService.Action action) {
        if (key.strip().length() < 32) return ResponseEntity.notFound().build();
        if (!authorized(token))
            return ResponseEntity.status(401).build();
        return ResponseEntity.ok(service.apply(reservation,instance,action));
    }
}
