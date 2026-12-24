package com.nalanda.api.feature.units;

import java.util.List;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nalanda.api.common.ConflictException;
import com.nalanda.api.common.ResourceNotFoundException;
import com.nalanda.api.common.persistence.JpaNativeQuery;
import com.nalanda.api.common.persistence.NativeRow;

@Service
public class UnitsService {

    private final JpaNativeQuery jdbc;

    public UnitsService(JpaNativeQuery jdbc) {
        this.jdbc = jdbc;
    }

    public UnitListResponse list() {
        List<UnitResponse> items = jdbc.query("""
                SELECT id, unit_code, unit_name, description, status
                FROM units
                ORDER BY unit_name
                """, this::map);
        return new UnitListResponse(items, items.size());
    }

    public UnitResponse get(Long id) {
        return jdbc.query("""
                SELECT id, unit_code, unit_name, description, status
                FROM units
                WHERE id = ?
                """, this::map, id).stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Unit not found: " + id));
    }

    @Transactional
    public UnitResponse create(UnitRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        String name = request.name().trim();
        String description = request.description() == null || request.description().isBlank()
                ? null : request.description().trim();

        if (unitCodeExists(code)) {
            throw duplicateCode(code);
        }

        Long id;
        try {
            id = jdbc.insertAndReturnId(
                    "INSERT INTO units (unit_code, unit_name, description, status) VALUES (?, ?, ?, 'ACTIVE')",
                    code, name, description);
        } catch (DataIntegrityViolationException exception) {
            throw duplicateCode(code);
        }

        if (id == null) {
            throw new IllegalStateException("The database did not return the new Unit ID");
        }
        return new UnitResponse(id, code, name, description, "ACTIVE");
    }

    @Transactional
    public UnitResponse update(Long id, UnitRequest request) {
        UnitResponse current = get(id);
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        String name = request.name().trim();
        String description = request.description() == null || request.description().isBlank()
                ? null : request.description().trim();

        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM units WHERE LOWER(unit_code) = LOWER(?) AND id <> ?",
                Integer.class, code, id);
        if (count != null && count > 0) {
            throw duplicateCode(code);
        }

        try {
            jdbc.update("UPDATE units SET unit_code = ?, unit_name = ?, description = ? WHERE id = ?",
                    code, name, description, id);
        } catch (DataIntegrityViolationException exception) {
            throw duplicateCode(code);
        }
        return new UnitResponse(id, code, name, description, current.status());
    }

    @Transactional
    public void delete(Long id) {
        UnitResponse unit = get(id);
        Integer sbuCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sbu WHERE unit_id = ?", Integer.class, id);
        if (sbuCount != null && sbuCount > 0) {
            throw new ConflictException("Cannot delete Unit " + unit.name()
                    + " because one or more SBUs are assigned to it");
        }

        try {
            int deleted = jdbc.update("DELETE FROM units WHERE id = ?", id);
            if (deleted == 0) {
                throw new ResourceNotFoundException("Unit not found: " + id);
            }
        } catch (DataIntegrityViolationException exception) {
            throw new ConflictException("Cannot delete Unit " + unit.name()
                    + " because one or more SBUs are assigned to it");
        }
    }

    private boolean unitCodeExists(String code) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM units WHERE LOWER(unit_code) = LOWER(?)", Integer.class, code);
        return count != null && count > 0;
    }

    private ConflictException duplicateCode(String code) {
        return new ConflictException("Unit code " + code + " already exists");
    }

    private UnitResponse map(NativeRow result, int rowNumber) {
        return new UnitResponse(result.getLong("id"), result.getString("unit_code"),
                result.getString("unit_name"), result.getString("description"),
                result.getString("status"));
    }
}
