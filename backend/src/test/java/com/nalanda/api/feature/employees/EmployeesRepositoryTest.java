package com.nalanda.api.feature.employees;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.core.RowMapper;

import com.nalanda.api.common.ResourceNotFoundException;

class EmployeesRepositoryTest {

    @Test
    void requiresDepartmentToBeAddedByAdminForSelectedUnit() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), eq(Integer.class))).thenReturn(1);
        doAnswer(invocation -> invocation.<String>getArgument(0).startsWith("SELECT id FROM units")
                ? List.of(7L) : List.of())
                .when(jdbc).query(anyString(), org.mockito.ArgumentMatchers.<RowMapper<Long>>any(),
                        any(Object[].class));
        EmployeesRepository repository = new EmployeesRepository(jdbc);
        EmployeeRequest request = new EmployeeRequest("123", "Employee", null, "New Department", "Quality Wing",
                "employee@bel.co.in", null, null, null, null, null, "ACTIVE");

        ResourceNotFoundException exception = assertThrows(
                ResourceNotFoundException.class, () -> repository.create(request));

        assertEquals("Department New Department does not exist in the selected Unit. Ask an admin to add it.",
                exception.getMessage());
        verify(jdbc, never()).update(any(PreparedStatementCreator.class));
    }
}
