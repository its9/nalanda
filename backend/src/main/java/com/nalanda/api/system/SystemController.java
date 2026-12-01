package com.nalanda.api.system;


/* Exposes system-level endpoints such as the service health check. */
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/system")
public class SystemController {

    @GetMapping("/health")
    public HealthResponse health() {
        return new HealthResponse("UP", "nalanda-backend-api", Instant.now());
    }

    @GetMapping("/time")
    public TimeResponse time() {
        ZonedDateTime now = ZonedDateTime.now(ZoneId.of("Asia/Kolkata"));
        return new TimeResponse(
                now.format(DateTimeFormatter.ofPattern("d MMMM yyyy")),
                now.format(DateTimeFormatter.ofPattern("EEEE")),
                now.toInstant());
    }

    public record HealthResponse(String status, String service, Instant timestamp) {
    }

    public record TimeResponse(String date, String weekday, Instant timestamp) {
    }
}