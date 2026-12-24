package com.nalanda.api.feature.trainingmaster;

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
public class TrainingMasterService {

    private static final String SELECT_SQL = """
            SELECT tm.training_id, tm.training_code, tm.training_name, tm.description,
                   tm.repeat_after_years, tm.is_active, tm.program_type
            FROM training_master tm
            """;

    private final JpaNativeQuery jdbc;

    public TrainingMasterService(JpaNativeQuery jdbc) {
        this.jdbc = jdbc;
    }

    public TrainingMasterListResponse list() {
        List<TrainingMasterResponse> items = jdbc.query(
                SELECT_SQL + " ORDER BY training_name", this::map);
        return new TrainingMasterListResponse(items, items.size());
    }

    public TrainingMasterResponse get(Long id) {
        return jdbc.query(SELECT_SQL + " WHERE training_id = ?", this::map, id).stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Training master record not found: " + id));
    }

    @Transactional
    public TrainingMasterResponse create(TrainingMasterRequest request) {
        String code = normalizeCode(request.code());
        String name = request.name().trim();
        String description = normalizeDescription(request.description());
        ensureCodeAvailable(code, null);

        Long id;
        try {
            id = jdbc.insertAndReturnId("""
                    INSERT INTO training_master
                        (training_code, training_name, description, repeat_after_years, is_active, program_type)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, code, name, description, request.repeatAfterYears(), request.active(),
                    normalizeProgramType(request.programType()));
        } catch (DataIntegrityViolationException exception) {
            throw duplicateCode(code);
        }
        if (id == null) {
            throw new IllegalStateException("The database did not return the new training ID");
        }
        return get(id);
    }

    @Transactional
    public TrainingMasterResponse update(Long id, TrainingMasterRequest request) {
        get(id);
        String code = normalizeCode(request.code());
        String name = request.name().trim();
        String description = normalizeDescription(request.description());
        ensureCodeAvailable(code, id);

        try {
            jdbc.update("""
                    UPDATE training_master
                    SET training_code = ?, training_name = ?, description = ?,
                        repeat_after_years = ?, is_active = ?, program_type = ?
                    WHERE training_id = ?
                    """, code, name, description, request.repeatAfterYears(), request.active(),
                    normalizeProgramType(request.programType()), id);
        } catch (DataIntegrityViolationException exception) {
            throw duplicateCode(code);
        }
        return get(id);
    }

    @Transactional
    public void delete(Long id) {
        TrainingMasterResponse training = get(id);
        Integer programCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM programs WHERE training_id = ?", Integer.class, id);
        if (programCount != null && programCount > 0) {
            throw new ConflictException("Cannot delete " + training.name()
                    + " because one or more programs use it");
        }

        int deleted = jdbc.update("DELETE FROM training_master WHERE training_id = ?", id);
        if (deleted == 0) {
            throw new ResourceNotFoundException("Training master record not found: " + id);
        }
    }

    private void ensureCodeAvailable(String code, Long excludedId) {
        if (code == null) {
            return;
        }
        String sql = "SELECT COUNT(*) FROM training_master WHERE LOWER(training_code) = LOWER(?)";
        Integer count = excludedId == null
                ? jdbc.queryForObject(sql, Integer.class, code)
                : jdbc.queryForObject(sql + " AND training_id <> ?", Integer.class, code, excludedId);
        if (count != null && count > 0) {
            throw duplicateCode(code);
        }
    }

    private String normalizeCode(String code) {
        return code == null || code.isBlank() ? null : code.trim().toUpperCase(Locale.ROOT);
    }

    private String normalizeDescription(String description) {
        return description == null || description.isBlank() ? null : description.trim();
    }

    private String normalizeProgramType(String programType) {
        return programType == null || programType.isBlank() ? null : programType.trim();
    }

    private ConflictException duplicateCode(String code) {
        return new ConflictException("Training code " + code + " already exists");
    }

    private TrainingMasterResponse map(NativeRow row, int rowNumber) {
        String repeatAfterYears = row.getString("repeat_after_years");
        return new TrainingMasterResponse(row.getLong("training_id"), row.getString("training_code"),
                row.getString("training_name"), row.getString("description"),
                repeatAfterYears == null ? null : Integer.valueOf(repeatAfterYears),
                row.getBoolean("is_active"), row.getString("program_type"));
    }
}
