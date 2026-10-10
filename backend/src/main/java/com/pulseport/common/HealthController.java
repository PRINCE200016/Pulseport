package com.pulseport.common;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/health")
@Tag(name = "Health", description = "Keep-alive ping endpoint (no database access)")
public class HealthController {

    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize("permitAll()")
    @Operation(summary = "Keep-alive health ping", description = "Returns UP status without touching the database to protect free-tier compute hours.")
    public ResponseEntity<Map<String, String>> health() {
        return ResponseEntity.ok(Collections.singletonMap("status", "UP"));
    }
}
