package com.nalanda.api.feature.employees;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import com.nalanda.api.common.persistence.JpaNativeQuery;
import com.nalanda.api.common.persistence.NativeRowMapper;

class EmployeesRepositoryTest {

    @Test
    void createsEmployeeUsingSbuReference() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        when(jdbc.queryForObject(anyString(), eq(Integer.class))).thenReturn(1);
        doAnswer(invocation -> {
            String sql = invocation.getArgument(0);
            if (sql.startsWith("SELECT id FROM units")) return List.of(7L);
            if (sql.startsWith("SELECT id FROM sbu")) return List.of(8L);
            return List.of();
        })
                .when(jdbc).query(anyString(), org.mockito.ArgumentMatchers.<NativeRowMapper<Long>>any(),
                        any(Object[].class));
        EmployeesRepository repository = spy(new EmployeesRepository(jdbc));
        EmployeeResponse response = new EmployeeResponse("123", "Employee", "Quality SBU", "QUALITY", "Quality Wing",
                "employee@bel.co.in", null, null, null, null, null, "ACTIVE");
        doReturn(Optional.of(response)).when(repository).findByEmployeeId("123");
        EmployeeRequest request = new EmployeeRequest("123", "Employee", "Quality SBU", "Quality Wing",
                "employee@bel.co.in", null, null, null, null, null, "ACTIVE");

        assertEquals(response, repository.create(request));

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).update(sql.capture(), any(Object[].class));
        assertTrue(sql.getValue().startsWith(
                "INSERT INTO employees (employee_number, employee_name, sbu_id,"));
        assertFalse(sql.getValue().contains(", email,"));
    }
}
