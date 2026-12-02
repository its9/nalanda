package com.nalanda.api.feature.departments;


/* Business workflows for the departments feature; coordinates persistence and related services. */
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nalanda.api.common.ConflictException;
import com.nalanda.api.common.ResourceNotFoundException;
import com.nalanda.api.feature.employees.EmployeeListResponse;
import com.nalanda.api.feature.employees.EmployeesService;

@Service
public class DepartmentsService {

    private static final String SELECT_SQL = """
            SELECT d.id, d.dept_code, d.dept_name, d.description, d.status,
                   u.unit_code, u.unit_name
            FROM departments d
            JOIN units u ON u.id = d.unit_id
            """;

    private final JdbcTemplate jdbc;
    private final EmployeesService employeesService;

    public DepartmentsService(JdbcTemplate jdbc, EmployeesService employeesService) {
        this.jdbc = jdbc;
        this.employeesService = employeesService;
    }

    public DepartmentListResponse list() {
        List<DepartmentResponse> items = jdbc.query(SELECT_SQL + " ORDER BY u.unit_name, d.dept_name", this::map);
        return new DepartmentListResponse(items, items.size());
    }

    public DepartmentResponse get(Long id) {
        return jdbc.query(SELECT_SQL + " WHERE d.id = ?", this::map, id).stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Department not found: " + id));
    }

    @Transactional
    public DepartmentResponse create(DepartmentRequest request) {
        Long unitId = findActiveUnitId(request.unitCode());
        String name = request.name().trim();
        ensureNameAvailable(name, unitId, null);
        String code = request.code() == null || request.code().isBlank()
                ? generateCode(name, unitId)
                : request.code().trim().toUpperCase(Locale.ROOT);
        ensureCodeAvailable(code, unitId, null);

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    "INSERT INTO departments (unit_id, dept_code, dept_name, description) VALUES (?, ?, ?, ?)",
                    new String[] { "id" });
            statement.setLong(1, unitId);
            statement.setString(2, code);
            statement.setString(3, name);
            statement.setString(4, request.description());
            return statement;
        }, keyHolder);
        Number id = keyHolder.getKey();
        if (id == null) {
            throw new IllegalStateException("The database did not return the new department ID");
        }
        return get(id.longValue());
    }

    @Transactional
    public DepartmentResponse update(Long id, DepartmentRequest request) {
        DepartmentResponse current = get(id);
        Long unitId = findActiveUnitId(request.unitCode());
        String name = request.name().trim();
        ensureNameAvailable(name, unitId, id);

        Long currentUnitId = findActiveUnitId(current.unitCode());
        if (!currentUnitId.equals(unitId) && employeeCount(id) > 0) {
            throw new ConflictException("Cannot change the Unit because employees are assigned to this department");
        }

        String code = request.code() == null || request.code().isBlank()
                ? current.code()
                : request.code().trim().toUpperCase(Locale.ROOT);
        ensureCodeAvailable(code, unitId, id);
        jdbc.update("UPDATE departments SET unit_id = ?, dept_code = ?, dept_name = ?, description = ? WHERE id = ?",
                unitId, code, name, request.description(), id);
        return get(id);
    }

    @Transactional
    public void delete(Long id) {
        DepartmentResponse department = get(id);
        int employees = employeeCount(id);
        if (employees > 0) {
            throw new ConflictException("Cannot delete department " + department.name()
                    + " because " + employees + " employees are assigned to it");
        }
        jdbc.update("DELETE FROM departments WHERE id = ?", id);
    }

    public EmployeeListResponse employees(Long id) {
        DepartmentResponse department = get(id);
        return employeesService.list(department.code(), department.unitCode());
    }

    private Long findActiveUnitId(String unitCode) {
        return jdbc.query("SELECT id FROM units WHERE LOWER(unit_code) = LOWER(?) AND status = 'ACTIVE'",
                        (result, row) -> result.getLong("id"), unitCode)
                .stream().findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Active Unit not found: " + unitCode));
    }

    private void ensureNameAvailable(String name, Long unitId, Long excludedDepartmentId) {
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM departments WHERE unit_id = ? AND LOWER(dept_name) = LOWER(?)");
        List<Object> arguments = new ArrayList<>(List.of(unitId, name));
        if (excludedDepartmentId != null) {
            sql.append(" AND id <> ?");
            arguments.add(excludedDepartmentId);
        }
        Integer count = jdbc.queryForObject(sql.toString(), Integer.class, arguments.toArray());
        if (count != null && count > 0) {
            throw new ConflictException("Department " + name + " already exists in the selected Unit");
        }
    }

    private void ensureCodeAvailable(String code, Long unitId, Long excludedDepartmentId) {
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM departments WHERE unit_id = ? AND LOWER(dept_code) = LOWER(?)");
        List<Object> arguments = new ArrayList<>(List.of(unitId, code));
        if (excludedDepartmentId != null) {
            sql.append(" AND id <> ?");
            arguments.add(excludedDepartmentId);
        }
        Integer count = jdbc.queryForObject(sql.toString(), Integer.class, arguments.toArray());
        if (count != null && count > 0) {
            throw new ConflictException("Department code " + code + " already exists in the selected Unit");
        }
    }

    private String generateCode(String name, Long unitId) {
        for (int suffix = 1; suffix > 0; suffix++) {
            String code = generatedDepartmentCode(name, suffix);
            Integer count = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM departments WHERE unit_id = ? AND LOWER(dept_code) = LOWER(?)",
                    Integer.class, unitId, code);
            if (count == null || count == 0) {
                return code;
            }
        }
        throw new ConflictException("Could not generate a unique department code for " + name);
    }

    static String generatedDepartmentCode(String departmentName, int suffix) {
        String baseCode = departmentName.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]+", "");
        if (baseCode.isEmpty()) {
            baseCode = "DEPT";
        }
        String suffixText = suffix == 1 ? "" : "-" + suffix;
        int codeLength = 20 - suffixText.length();
        return baseCode.substring(0, Math.min(baseCode.length(), codeLength)) + suffixText;
    }

    private int employeeCount(Long departmentId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM employees WHERE department_id = ?", Integer.class, departmentId);
        return count == null ? 0 : count;
    }

    private DepartmentResponse map(ResultSet result, int rowNumber) throws java.sql.SQLException {
        return new DepartmentResponse(result.getLong("id"), result.getString("dept_code"),
                result.getString("dept_name"), result.getString("unit_code"), result.getString("unit_name"),
                result.getString("description"), result.getString("status"));
    }
}
