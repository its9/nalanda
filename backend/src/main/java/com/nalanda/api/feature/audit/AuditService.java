package com.nalanda.api.feature.audit;


/* Business workflows for the audit feature; coordinates persistence and related services. */
import java.util.List;

import org.springframework.stereotype.Service;

import com.nalanda.api.common.ModuleResponse;

@Service
public class AuditService {

    public ModuleResponse list() {
        return new ModuleResponse("audit", List.of());
    }
}