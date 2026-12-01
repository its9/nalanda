package com.nalanda.api.feature.audit;


/* HTTP adapter for audit endpoints; validates requests and delegates to the feature service. */
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.nalanda.api.common.ModuleResponse;

@RestController
@RequestMapping("/audit")
public class AuditController {

    private final AuditService service;

    public AuditController(AuditService service) {
        this.service = service;
    }

    @GetMapping
    public ModuleResponse list() {
        return service.list();
    }
}