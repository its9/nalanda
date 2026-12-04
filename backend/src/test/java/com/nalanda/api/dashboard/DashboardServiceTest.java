package com.nalanda.api.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;

import com.nalanda.api.common.persistence.JpaNativeQuery;
import com.nalanda.api.common.persistence.NativeRowMapper;

class DashboardServiceTest {

    @Test
    void countsEmployeesByUnitThroughTheirSbu() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        when(jdbc.<DashboardService.UnitEmployeeCount>query(
                contains("LEFT JOIN sbu s ON s.unit_id = u.id"),
                ArgumentMatchers.<NativeRowMapper<DashboardService.UnitEmployeeCount>>any()))
                .thenReturn(List.of(
                        new DashboardService.UnitEmployeeCount("Bengaluru", 3),
                        new DashboardService.UnitEmployeeCount("Chennai", 5),
                        new DashboardService.UnitEmployeeCount("Mysuru", 0)));

        DashboardController.ChartData result = new DashboardService(jdbc).employees();

        assertEquals(List.of("Bengaluru", "Chennai", "Mysuru"), result.labels());
        assertEquals(List.of(3L, 5L, 0L), result.values());
        verify(jdbc).query(contains("LEFT JOIN employees e ON e.sbu_id = s.id"),
                ArgumentMatchers.<NativeRowMapper<DashboardService.UnitEmployeeCount>>any());
    }

    @Test
    void countsEmployeesPresentInCompletedCertificationPrograms() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        when(jdbc.queryForObject(contains("LOWER(TRIM(pt.type_name)) = 'certification'"), eq(Long.class)))
                .thenReturn(12L);

        long result = new DashboardService(jdbc).certifications();

        assertEquals(12, result);
        verify(jdbc).queryForObject(
                ArgumentMatchers.<String>argThat(sql -> sql.contains("COUNT(DISTINCT a.employee_id)")
                        && sql.contains("UPPER(TRIM(p.status)) = 'COMPLETED'")
                        && sql.contains("UPPER(TRIM(a.status)) = 'PRESENT'")),
                eq(Long.class));
    }
}
