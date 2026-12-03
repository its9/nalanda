package com.nalanda.api.feature.sbus;

/* SBU management workflows and database access. */
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nalanda.api.common.ConflictException;
import com.nalanda.api.common.ResourceNotFoundException;
import com.nalanda.api.common.persistence.JpaNativeQuery;
import com.nalanda.api.common.persistence.NativeRow;

@Service
public class SbusService {

    private static final String SELECT_SQL = """
            SELECT s.id, s.sbu_code, s.sbu_name, s.description, s.status,
                   u.unit_code, u.unit_name
            FROM sbu s
            JOIN units u ON u.id = s.unit_id
            """;

    private final JpaNativeQuery jdbc;

    public SbusService(JpaNativeQuery jdbc) {
        this.jdbc = jdbc;
    }

    public SbuListResponse list(String unitCode) {
        StringBuilder sql = new StringBuilder(SELECT_SQL);
        List<Object> arguments = new ArrayList<>();
        if (unitCode != null && !unitCode.isBlank()) {
            sql.append(" WHERE LOWER(u.unit_code) = LOWER(?) OR LOWER(u.unit_name) = LOWER(?)");
            arguments.add(unitCode);
            arguments.add(unitCode);
        }
        sql.append(" ORDER BY u.unit_name, s.sbu_name");
        List<SbuResponse> items = jdbc.query(sql.toString(), this::map, arguments.toArray());
        return new SbuListResponse(items, items.size());
    }

    public SbuResponse get(Long id) {
        return jdbc.query(SELECT_SQL + " WHERE s.id = ?", this::map, id).stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("SBU not found: " + id));
    }

    @Transactional
    public SbuResponse create(SbuRequest request) {
        Long unitId = findActiveUnitId(request.unitCode());
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        String name = request.name().trim();
        ensureAvailable(code, name, unitId, null);

        Long id = jdbc.insertAndReturnId(
                "INSERT INTO sbu (unit_id, sbu_code, sbu_name, description, status) VALUES (?, ?, ?, ?, ?)",
                unitId, code, name, request.description(), normalizeStatus(request.status()));
        if (id == null) {
            throw new IllegalStateException("The database did not return the new SBU ID");
        }
        return get(id);
    }

    @Transactional
    public SbuResponse update(Long id, SbuRequest request) {
        SbuResponse current = get(id);
        Long unitId = findActiveUnitId(request.unitCode());
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        String name = request.name().trim();
        ensureAvailable(code, name, unitId, id);

        Long currentUnitId = findActiveUnitId(current.unitCode());
        if (!currentUnitId.equals(unitId) && employeeCount(id) > 0) {
            throw new ConflictException("Cannot change the Unit while employees use this SBU");
        }
        jdbc.update(
                "UPDATE sbu SET unit_id = ?, sbu_code = ?, sbu_name = ?, description = ?, status = ? WHERE id = ?",
                unitId, code, name, request.description(), normalizeStatus(request.status()), id);
        return get(id);
    }

    @Transactional
    public void delete(Long id) {
        SbuResponse sbu = get(id);
        int employees = employeeCount(id);
        if (employees > 0) {
            throw new ConflictException("Cannot delete SBU " + sbu.name()
                    + " because " + employees + " employees are assigned to it");
        }
        jdbc.update("DELETE FROM sbu WHERE id = ?", id);
    }

    private Long findActiveUnitId(String unitCode) {
        return jdbc.query("SELECT id FROM units WHERE LOWER(unit_code) = LOWER(?) AND status = 'ACTIVE'",
                        (result, row) -> result.getLong("id"), unitCode)
                .stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Active Unit not found: " + unitCode));
    }

    private void ensureAvailable(String code, String name, Long unitId, Long excludedId) {
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM sbu WHERE unit_id = ? AND (LOWER(sbu_code) = LOWER(?) OR LOWER(sbu_name) = LOWER(?))");
        List<Object> arguments = new ArrayList<>(List.of(unitId, code, name));
        if (excludedId != null) {
            sql.append(" AND id <> ?");
            arguments.add(excludedId);
        }
        Integer count = jdbc.queryForObject(sql.toString(), Integer.class, arguments.toArray());
        if (count != null && count > 0) {
            throw new ConflictException("SBU code or name already exists in the selected Unit");
        }
    }

    private int employeeCount(Long sbuId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM employees WHERE sbu_id = ?", Integer.class, sbuId);
        return count == null ? 0 : count;
    }

    private String normalizeStatus(String status) {
        if (status == null || status.isBlank()) {
            return "ACTIVE";
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!normalized.equals("ACTIVE") && !normalized.equals("INACTIVE")) {
            throw new IllegalArgumentException("SBU status must be ACTIVE or INACTIVE");
        }
        return normalized;
    }

    private SbuResponse map(NativeRow result, int rowNumber) {
        return new SbuResponse(result.getLong("id"), result.getString("sbu_code"),
                result.getString("sbu_name"), result.getString("unit_code"),
                result.getString("unit_name"), result.getString("description"),
                result.getString("status"));
    }
}
