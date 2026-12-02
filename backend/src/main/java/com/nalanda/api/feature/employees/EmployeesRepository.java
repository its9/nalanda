package com.nalanda.api.feature.employees;


/* Database queries and row mapping for the employees feature. */
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import com.nalanda.api.common.ResourceNotFoundException;

@Repository
public class EmployeesRepository {

    private final JdbcTemplate jdbc;

    public EmployeesRepository(JdbcTemplate jdbc) {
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

    public List<EmployeeResponse> list(String department, String unit) {
        StringBuilder sql = new StringBuilder(selectSql());
        List<Object> args = new ArrayList<>();
        if (department != null && !department.isBlank()) {
            sql.append(" WHERE LOWER(d.dept_code) = LOWER(?) OR LOWER(d.dept_name) = LOWER(?)");
            args.add(department);
            args.add(department);
        }
        if (unit != null && !unit.isBlank()) {
            sql.append(department != null && !department.isBlank() ? " AND " : " WHERE ");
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
            sql.append(" AND LOWER(e.name) LIKE LOWER(?)");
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
        Map<String, List<EmployeeOption>> departments = new LinkedHashMap<>();
        jdbc.query("SELECT u.unit_code, d.dept_code, d.dept_name FROM departments d JOIN units u ON u.id = d.unit_id "
                + "WHERE d.status = 'ACTIVE' ORDER BY u.unit_name, d.dept_name",
            (result, row) -> new String[] { result.getString("unit_code"), result.getString("dept_code"), result.getString("dept_name") })
            .forEach(values -> departments.computeIfAbsent(values[0], key -> new ArrayList<>())
                .add(new EmployeeOption(values[1], values[2])));
        return new EmployeeOptionsResponse(units, departments);
    }

    public EmployeeResponse create(EmployeeRequest request) {
        Long unitId = findUnitId(request.unit());
        Long departmentId = findDepartmentId(request.department(), unitId);
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO employees (employee_number, employee_name, sbu, unit_id, department_id, designation, bel_email, personal_email, email, phone, internal_phone_number, joining_date, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
            statement.setString(1, request.employeeId());
            statement.setString(2, request.name());
            statement.setString(3, request.sbu());
            statement.setLong(4, unitId);
            statement.setLong(5, departmentId);
            statement.setString(6, request.designation());
            statement.setString(7, request.belEmail());
            statement.setString(8, request.personalEmail());
            statement.setString(9, request.belEmail());
            statement.setString(10, request.phone());
            statement.setString(11, request.internalPhone());
            statement.setDate(12, request.joiningDate() == null ? null : java.sql.Date.valueOf(request.joiningDate()));
            statement.setString(13, request.status() == null ? "ACTIVE" : request.status());
            return statement;
        });
        return findByEmployeeId(request.employeeId()).orElseThrow();
    }

    public EmployeeResponse update(String currentEmployeeId, EmployeeRequest request) {
        findByEmployeeId(currentEmployeeId).orElseThrow();
        Long unitId = findUnitId(request.unit());
        Long departmentId = findDepartmentId(request.department(), unitId);
        jdbc.update("UPDATE employees SET employee_number = ?, employee_name = ?, sbu = ?, unit_id = ?, department_id = ?, designation = ?, bel_email = ?, personal_email = ?, email = ?, phone = ?, internal_phone_number = ?, joining_date = ?, status = ? WHERE employee_number = ?",
            request.employeeId(), request.name(), request.sbu(), unitId, departmentId,
            request.designation(), request.belEmail(), request.personalEmail(), request.belEmail(),
            request.phone(), request.internalPhone(),
            request.joiningDate() == null ? null : java.sql.Date.valueOf(request.joiningDate()),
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
        StringBuilder csv = new StringBuilder("employeeId,name,sbu,department,unit,belEmail,personalEmail,phone,internalPhone,designation,joiningDate,status\n");
        list(null, null).forEach(employee -> csv.append(row(employee.employeeId(), employee.name(), employee.sbu(),
            employee.department(), employee.unit(), employee.belEmail(), employee.personalEmail(), employee.phone(), employee.internalPhone(), employee.designation(),
                employee.joiningDate() == null ? "" : employee.joiningDate().toString(), employee.status())));
        return csv.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private Long findDepartmentId(String value, Long unitId) {
        return jdbc.query("SELECT id FROM departments WHERE unit_id = ? "
                        + "AND (LOWER(dept_code) = LOWER(?) OR LOWER(dept_name) = LOWER(?)) "
                        + "ORDER BY CASE WHEN LOWER(dept_name) = LOWER(?) THEN 0 ELSE 1 END LIMIT 1",
                (result, row) -> result.getLong("id"), unitId, value, value, value)
                .stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Department " + value
                        + " does not exist in the selected Unit. Ask an admin to add it."));
    }

    private Long findUnitId(String value) {
        return jdbc.query("SELECT id FROM units WHERE LOWER(unit_code) = LOWER(?) OR LOWER(unit_name) = LOWER(?) LIMIT 1",
            (result, row) -> result.getLong("id"), value, value).stream().findFirst()
            .orElseThrow(() -> new ResourceNotFoundException("Unit not found: " + value));
    }

    private String selectSql() {
        return "SELECT e.employee_number AS employee_code, e.employee_name AS name, e.sbu, e.bel_email, e.personal_email, e.phone, e.internal_phone_number, e.designation, e.joining_date, e.status, d.dept_code, d.dept_name, u.unit_code, u.unit_name FROM employees e JOIN departments d ON d.id = e.department_id JOIN units u ON u.id = e.unit_id";
    }

    private EmployeeResponse map(ResultSet result, int rowNumber) throws java.sql.SQLException {
        java.sql.Date joiningDate = result.getDate("joining_date");
        return new EmployeeResponse(result.getString("employee_code"), result.getString("name"),
                result.getString("sbu"),
                result.getString("dept_name"), result.getString("unit_name"),
                result.getString("bel_email"), result.getString("personal_email"),
                result.getString("phone"), result.getString("internal_phone_number"), result.getString("designation"),
            joiningDate == null ? null : joiningDate.toLocalDate(), result.getString("status"));
    }

    private String row(String... values) {
        return java.util.Arrays.stream(values).map(value -> value == null ? "" : value.replace(",", " "))
                .collect(java.util.stream.Collectors.joining(",")) + "\n";
    }
}
