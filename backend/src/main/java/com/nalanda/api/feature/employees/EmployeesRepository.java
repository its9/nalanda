package com.nalanda.api.feature.employees;


/* Database queries and row mapping for the employees feature. */
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Repository;

import com.nalanda.api.common.ResourceNotFoundException;
import com.nalanda.api.common.persistence.JpaNativeQuery;
import com.nalanda.api.common.persistence.NativeRow;

@Repository
public class EmployeesRepository {

    private final JpaNativeQuery jdbc;

    public EmployeesRepository(JpaNativeQuery jdbc) {
        this.jdbc = jdbc;
        ensureJoiningDateColumn();
    }

    private void ensureJoiningDateColumn() {
        Integer columns = jdbc.queryForObject("""
                SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'employees' AND column_name = 'joining_date'
                """, Integer.class);
        if (columns != null && columns == 0) {
            jdbc.execute("ALTER TABLE employees ADD COLUMN joining_date DATE NULL");
        }
    }

    public List<EmployeeResponse> list(String sbu, String unit) {
        StringBuilder sql = new StringBuilder(selectSql());
        List<Object> args = new ArrayList<>();
        if (sbu != null && !sbu.isBlank()) {
            sql.append(" WHERE (LOWER(s.sbu_name) = LOWER(?) OR LOWER(s.sbu_code) = LOWER(?))");
            args.add(sbu);
            args.add(sbu);
        }
        if (unit != null && !unit.isBlank()) {
            sql.append(sbu != null && !sbu.isBlank() ? " AND " : " WHERE ");
            sql.append("(LOWER(u.unit_code) = LOWER(?) OR LOWER(u.unit_name) = LOWER(?))");
            args.add(unit);
            args.add(unit);
        }
        sql.append(" ORDER BY e.employee_number");
        return jdbc.query(sql.toString(), this::map, args.toArray());
    }

    public Optional<EmployeeResponse> findByEmployeeId(String employeeId) {
        return jdbc.query(selectSql() + " WHERE e.employee_number = ?",
                this::map, employeeId).stream().findFirst();
    }

    public boolean existsByEmployeeId(String employeeId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM employees WHERE employee_number = ?",
                Integer.class, employeeId);
        return count != null && count > 0;
    }

    public boolean existsByEmployeeIdAndEmployeeIdNot(String employeeId, String excludedEmployeeId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM employees WHERE employee_number = ? AND employee_number <> ?",
                Integer.class, employeeId, excludedEmployeeId);
        return count != null && count > 0;
    }

    public Optional<EmployeeEmailOwner> findBelEmailOwner(String belEmail, String excludedEmployeeId) {
        StringBuilder sql = new StringBuilder(
                "SELECT employee_name, employee_number FROM employees WHERE LOWER(bel_email) = LOWER(?)");
        List<Object> args = new ArrayList<>();
        args.add(belEmail);
        if (excludedEmployeeId != null) {
            sql.append(" AND employee_number <> ?");
            args.add(excludedEmployeeId);
        }
        sql.append(" ORDER BY employee_number LIMIT 1");
        return jdbc.query(sql.toString(), (result, row) -> new EmployeeEmailOwner(
                result.getString("employee_name"), result.getString("employee_number")), args.toArray())
                .stream().findFirst();
    }

    public List<EmployeeResponse> search(String name, String employeeId) {
        StringBuilder sql = new StringBuilder(selectSql()).append(" WHERE 1 = 1");
        List<Object> args = new ArrayList<>();
        if (name != null && !name.isBlank()) {
            sql.append(" AND LOWER(e.employee_name) LIKE LOWER(?)");
            args.add("%" + name + "%");
        }
        if (employeeId != null && !employeeId.isBlank()) {
            sql.append(" AND e.employee_number = ?");
            args.add(employeeId);
        }
        sql.append(" ORDER BY e.employee_number");
        return jdbc.query(sql.toString(), this::map, args.toArray());
    }

    public EmployeeOptionsResponse options() {
        List<EmployeeOption> units = jdbc.query(
                "SELECT unit_code, unit_name FROM units WHERE status = 'ACTIVE' ORDER BY unit_name",
                (result, row) -> new EmployeeOption(result.getString("unit_code"), result.getString("unit_name")));
        Map<String, List<EmployeeOption>> sbus = new LinkedHashMap<>();
        jdbc.query("SELECT u.unit_code, s.sbu_code, s.sbu_name FROM sbu s JOIN units u ON u.id = s.unit_id "
                + "WHERE s.status = 'ACTIVE' AND u.status = 'ACTIVE' ORDER BY u.unit_name, s.sbu_name",
            (result, row) -> new String[] {
                result.getString("unit_code"), result.getString("sbu_code"), result.getString("sbu_name")
            })
            .forEach(values -> sbus.computeIfAbsent(values[0], key -> new ArrayList<>())
                    .add(new EmployeeOption(values[1], values[2])));
        return new EmployeeOptionsResponse(units, sbus);
    }

    public EmployeeResponse create(EmployeeRequest request) {
        Long unitId = findUnitId(request.unit());
        Long sbuId = findSbuId(request.sbuCode(), unitId);
        jdbc.update("INSERT INTO employees (employee_number, employee_name, sbu_id, designation, bel_email, personal_email, phone, internal_phone_number, joining_date, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                request.employeeId(), request.name(), sbuId,
                request.designation(), request.belEmail(), request.personalEmail(),
                request.phone(), request.internalPhone(), request.joiningDate(),
                request.status() == null ? "ACTIVE" : request.status());
        return findByEmployeeId(request.employeeId()).orElseThrow();
    }

    public EmployeeResponse update(String currentEmployeeId, EmployeeRequest request) {
        findByEmployeeId(currentEmployeeId).orElseThrow();
        Long unitId = findUnitId(request.unit());
        Long sbuId = findSbuId(request.sbuCode(), unitId);
        jdbc.update("UPDATE employees SET employee_number = ?, employee_name = ?, sbu_id = ?, designation = ?, bel_email = ?, personal_email = ?, phone = ?, internal_phone_number = ?, joining_date = ?, status = ? WHERE employee_number = ?",
            request.employeeId(), request.name(), sbuId,
            request.designation(), request.belEmail(), request.personalEmail(),
            request.phone(), request.internalPhone(),
            request.joiningDate(),
            request.status() == null ? "ACTIVE" : request.status(), currentEmployeeId);
        return findByEmployeeId(request.employeeId()).orElseThrow();
    }

    public int delete(String employeeId) {
        jdbc.update("DELETE FROM test_results WHERE employee_id = ?", employeeId);
        jdbc.update("DELETE FROM feedback WHERE employee_id = ?", employeeId);
        jdbc.update("DELETE FROM attendance WHERE employee_id = ?", employeeId);
        jdbc.update("DELETE FROM nominations WHERE employee_id = ?", employeeId);
        return jdbc.update("DELETE FROM employees WHERE employee_number = ?", employeeId);
    }

    public byte[] export() {
        StringBuilder csv = new StringBuilder("employeeId,name,sbu,unit,belEmail,personalEmail,phone,internalPhone,designation,joiningDate,status\n");
        list(null, null).forEach(employee -> csv.append(row(employee.employeeId(), employee.name(), employee.sbu(),
            employee.unit(), employee.belEmail(), employee.personalEmail(), employee.phone(), employee.internalPhone(), employee.designation(),
                employee.joiningDate() == null ? "" : employee.joiningDate().toString(), employee.status())));
        return csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private Long findUnitId(String value) {
        return jdbc.query("SELECT id FROM units WHERE LOWER(unit_code) = LOWER(?) OR LOWER(unit_name) = LOWER(?) LIMIT 1",
            (result, row) -> result.getLong("id"), value, value).stream().findFirst()
            .orElseThrow(() -> new ResourceNotFoundException("Unit not found: " + value));
    }

    private Long findSbuId(String value, Long unitId) {
        return jdbc.query("SELECT id FROM sbu WHERE unit_id = ? "
                        + "AND (LOWER(sbu_code) = LOWER(?) OR LOWER(sbu_name) = LOWER(?)) LIMIT 1",
                (result, row) -> result.getLong("id"), unitId, value, value).stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(
                        "SBU " + value + " does not exist in the selected Unit"));
    }

    private String selectSql() {
        return "SELECT e.employee_number AS employee_code, e.employee_name AS name, s.sbu_name AS sbu, "
                + "s.sbu_code, e.bel_email, e.personal_email, e.phone, e.internal_phone_number, "
                + "e.designation, e.joining_date, e.status, u.unit_code, u.unit_name "
                + "FROM employees e JOIN sbu s ON s.id = e.sbu_id JOIN units u ON u.id = s.unit_id";
    }

    private EmployeeResponse map(NativeRow result, int rowNumber) {
        java.sql.Date joiningDate = result.getDate("joining_date");
        return new EmployeeResponse(result.getString("employee_code"), result.getString("name"),
                result.getString("sbu"), result.getString("sbu_code"), result.getString("unit_name"),
                result.getString("bel_email"), result.getString("personal_email"),
                result.getString("phone"), result.getString("internal_phone_number"), result.getString("designation"),
            joiningDate == null ? null : joiningDate.toLocalDate(), result.getString("status"));
    }

    private String row(String... values) {
        return java.util.Arrays.stream(values).map(value -> value == null ? "" : value.replace(",", " "))
                .collect(java.util.stream.Collectors.joining(",")) + "\n";
    }
}
