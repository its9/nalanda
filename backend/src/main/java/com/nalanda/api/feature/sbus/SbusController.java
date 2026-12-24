package com.nalanda.api.feature.sbus;

/* HTTP adapter for SBU management. */
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/sbus")
public class SbusController {

    private final SbusService service;

    public SbusController(SbusService service) {
        this.service = service;
    }

    @GetMapping
    public SbuListResponse list(@RequestParam(required = false) String unit) {
        return service.list(unit);
    }

    @GetMapping("/{id}")
    public SbuResponse get(@PathVariable Long id) {
        return service.get(id);
    }

    @PostMapping
    public ResponseEntity<SbuResponse> create(@Valid @RequestBody SbuRequest request) {
        return ResponseEntity.status(201).body(service.create(request));
    }

    @PutMapping("/{id}")
    public SbuResponse update(@PathVariable Long id, @Valid @RequestBody SbuRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
