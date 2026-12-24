package com.nalanda.api.feature.programs;


/* Database queries and row mapping for the programs feature. */
import java.time.LocalDate;
import java.time.DayOfWeek;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.nalanda.api.common.ResourceNotFoundException;
import com.nalanda.api.common.persistence.JpaNativeQuery;
import com.nalanda.api.common.persistence.NativeRow;

@Repository
public class ProgramsRepository {

    private final JpaNativeQuery jdbc;

    public ProgramsRepository(JpaNativeQuery jdbc) {
        this.jdbc = jdbc;
    }

    public List<String> types() {
        return jdbc.query("""
                SELECT DISTINCT TRIM(program_type) AS program_type
                FROM training_master
                WHERE program_type IS NOT NULL AND TRIM(program_type) <> ''
                ORDER BY program_type
                """, (result, row) -> result.getString("program_type"));
    }

    public List<ProgramResponse> list(String unit, String type, String status, Integer year, Integer month) {
        StringBuilder sql = new StringBuilder(selectSql()).append(" WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (type != null && !type.isBlank()) {
            sql.append(" AND LOWER(TRIM(tm.program_type)) = LOWER(?)");
            args.add(type);
        }
        if (status != null && !status.isBlank()) { sql.append(" AND LOWER(p.status) = LOWER(?)"); args.add(status); }
        if (year != null) { sql.append(" AND YEAR(p.start_date) = ?"); args.add(year); }
        if (month != null) { sql.append(" AND MONTH(p.start_date) = ?"); args.add(month); }
        sql.append(" ORDER BY p.id");
        return jdbc.query(sql.toString(), this::map, args.toArray());
    }

    public Optional<ProgramResponse> findById(Long id) {
        return jdbc.query(selectSql() + " WHERE p.id = ?", this::map, id).stream().findFirst();
    }

    public List<ProgramResponse> search(String name) {
        return jdbc.query(selectSql() + " WHERE LOWER(p.program_name) LIKE LOWER(?) ORDER BY p.id", this::map,
                "%" + (name == null ? "" : name) + "%");
    }

    @Transactional
    public ProgramResponse create(ProgramRequest request) {
        resolveTrainingProgramType(request);
        LocalDate startDate = scheduleDate(request.startDate(), request.endDate(), request.status(), true);
        LocalDate endDate = scheduleDate(request.startDate(), request.endDate(), request.status(), false);
        int programDays = resolveProgramDays(startDate, endDate, request.programDays());
        Long id = jdbc.insertAndReturnId(
                "INSERT INTO programs (batch_number, program_code, program_name, description, start_date, end_date, num_days, total_hours, status, training_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                request.batchNumber(), request.code(), request.name(), request.coordinator(),
                startDate, endDate, programDays, programDays * request.hoursPerDay(), request.status(),
                request.trainingId());
        syncHall(id, request.hall(), startDate, endDate);
        saveEligibleDesignations(id, request.eligibleDesignations());
        return findById(id).orElseThrow();
    }

    @Transactional
    public ProgramResponse update(Long id, ProgramRequest request) {
        findById(id).orElseThrow(() -> new ResourceNotFoundException("Program not found: " + id));
        resolveTrainingProgramType(request);
        LocalDate startDate = scheduleDate(request.startDate(), request.endDate(), request.status(), true);
        LocalDate endDate = scheduleDate(request.startDate(), request.endDate(), request.status(), false);
        int programDays = resolveProgramDays(startDate, endDate, request.programDays());
        jdbc.update("UPDATE programs SET batch_number = ?, program_code = ?, program_name = ?, description = ?, start_date = ?, end_date = ?, num_days = ?, total_hours = ?, status = ?, training_id = ? WHERE id = ?",
            request.batchNumber(), request.code(), request.name(), request.coordinator(),
                startDate,
                endDate,
                programDays, programDays * request.hoursPerDay(), request.status(), request.trainingId(), id);
        syncHall(id, request.hall(), startDate, endDate);
        saveEligibleDesignations(id, request.eligibleDesignations());
        return findById(id).orElseThrow();
    }

    public int delete(Long id) {
        return jdbc.update("DELETE FROM programs WHERE id = ?", id);
    }

    public ProgramResponse updateStatus(Long id, String status) {
        findById(id).orElseThrow(() -> new ResourceNotFoundException("Program not found: " + id));
        jdbc.update("UPDATE programs SET status = ? WHERE id = ?", status, id);
        return findById(id).orElseThrow();
    }

    private void resolveTrainingProgramType(ProgramRequest request) {
        String trainingType = jdbc.query("""
                SELECT program_type
                FROM training_master
                WHERE training_id = ?
                """, (result, row) -> result.getString("program_type"), request.trainingId())
                .stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Training master record not found: " + request.trainingId()));
        if (trainingType == null || trainingType.isBlank()) {
            throw new IllegalArgumentException("The selected Training Master record has no program type");
        }
    }

    private String selectSql() {
        return """
                SELECT p.id, p.batch_number, p.program_code, p.program_name, p.description, p.training_id,
                       tm.program_type AS program_type,
                       CASE WHEN p.status = 'CANCELLED' THEN 'CANCELLED'
                            WHEN p.status = 'PLANNED' THEN 'PLANNED'
                            WHEN p.start_date IS NOT NULL AND p.end_date IS NOT NULL AND CURRENT_DATE > p.end_date THEN 'COMPLETED'
                            WHEN p.start_date IS NOT NULL AND p.end_date IS NOT NULL AND CURRENT_DATE BETWEEN p.start_date AND p.end_date THEN 'ONGOING'
                            WHEN p.status IN ('SCHEDULED', 'ONGOING') THEN 'SCHEDULED'
                            ELSE p.status END AS effective_status,
                       p.num_days, p.total_hours, p.start_date, p.end_date, h.hall_name AS hall_name,
                       COALESCE((SELECT GROUP_CONCAT(pd.designation ORDER BY pd.designation SEPARATOR ',')
                                 FROM program_eligible_designations pd WHERE pd.program_id = p.id), '')
                           AS eligible_designations
                FROM programs p
                LEFT JOIN training_master tm ON tm.training_id = p.training_id
                LEFT JOIN program_halls ph ON ph.program_id = p.id
                LEFT JOIN halls h ON h.id = ph.hall_id
                """;
    }

    private ProgramResponse map(NativeRow result, int rowNumber) {
        int programDays = result.getInt("num_days");
        var storedTotalHours = result.getBigDecimal("total_hours");
        double totalHours = storedTotalHours == null ? 0 : storedTotalHours.doubleValue();
        java.sql.Date startSqlDate = result.getDate("start_date");
        java.sql.Date endSqlDate = result.getDate("end_date");
        LocalDate startDate = startSqlDate == null ? null : startSqlDate.toLocalDate();
        LocalDate endDate = endSqlDate == null ? null : endSqlDate.toLocalDate();
        String storedDesignations = result.getString("eligible_designations");
        String trainingId = result.getString("training_id");
        List<String> eligibleDesignations = storedDesignations == null || storedDesignations.isBlank()
                ? List.of()
                : List.of(storedDesignations.split(","));
        return new ProgramResponse(result.getLong("id"), result.getString("batch_number"), result.getString("program_code"), result.getString("program_name"), result.getString("description"),
            null, result.getString("hall_name"), result.getString("program_type"), result.getString("effective_status"),
            startDate == null ? null : startDate.getYear(), startDate == null ? null : startDate.getMonthValue(), programDays,
            programDays == 0 ? 0 : (int) Math.round(totalHours / programDays),
            startDate, endDate, eligibleDesignations, trainingId == null ? null : Long.valueOf(trainingId));
    }

    private void saveEligibleDesignations(Long programId, List<String> requestedDesignations) {
        if (requestedDesignations == null) return;
        jdbc.update("DELETE FROM program_eligible_designations WHERE program_id = ?", programId);
        List<String> designations = requestedDesignations.stream()
                        .filter(value -> value != null && !value.isBlank())
                        .map(value -> value.trim().toUpperCase(Locale.ROOT))
                        .distinct()
                        .sorted()
                        .toList();
        if (designations.isEmpty()) return;

        List<String> knownDesignations = jdbc.query("""
                SELECT DISTINCT UPPER(TRIM(designation))
                FROM employees
                WHERE designation IS NOT NULL AND TRIM(designation) <> ''
                """, (result, row) -> result.getString(1));
        for (String designation : designations) {
            if (!knownDesignations.contains(designation)) {
                throw new IllegalArgumentException("Employee designation not found: " + designation);
            }
            jdbc.update("INSERT INTO program_eligible_designations (program_id, designation) VALUES (?, ?)",
                    programId, designation);
        }
    }

    private void syncHall(Long programId, String hallName, LocalDate startDate, LocalDate endDate) {
        if (hallName == null || hallName.isBlank()) {
            jdbc.update("DELETE FROM program_halls WHERE program_id = ?", programId);
            return;
        }
        Long hallId = jdbc.query("SELECT id FROM halls WHERE hall_name = ? LIMIT 1",
                (result, row) -> result.getLong("id"), hallName).stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Hall not found: " + hallName));
        if (startDate != null && endDate != null && jdbc.queryForObject("""
                SELECT COUNT(*) FROM program_halls ph
                JOIN programs p ON p.id = ph.program_id
                WHERE ph.hall_id = ? AND ph.program_id <> ?
                  AND p.status IN ('SCHEDULED', 'ONGOING')
                  AND ph.from_date <= ? AND ph.to_date >= ?
                """, Integer.class, hallId, programId, endDate, startDate) > 0) {
            throw new IllegalArgumentException("The selected hall is not available for the selected dates");
        }
        jdbc.update("DELETE FROM program_halls WHERE program_id = ?", programId);
        jdbc.update("INSERT INTO program_halls (program_id, hall_id, from_date, to_date) VALUES (?, ?, ?, ?)",
                programId, hallId, startDate, endDate);
    }

    private LocalDate scheduleDate(LocalDate startDate, LocalDate endDate, String status, boolean start) {
        if ("PLANNED".equalsIgnoreCase(status) || "CANCELLED".equalsIgnoreCase(status)) return null;
        if (startDate == null || endDate == null) {
            throw new IllegalArgumentException("Start date and end date are required for scheduled programs");
        }
        if (endDate.isBefore(startDate)) {
            throw new IllegalArgumentException("End date cannot be before start date");
        }
        return start ? startDate : endDate;
    }

    private int calculateDays(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) return 0;
        int days = 0;
        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            if (date.getDayOfWeek() != DayOfWeek.SUNDAY) days++;
        }
        return days;
    }

    private int resolveProgramDays(LocalDate startDate, LocalDate endDate, Integer requestedDays) {
        return requestedDays == null ? calculateDays(startDate, endDate) : requestedDays;
    }

}
