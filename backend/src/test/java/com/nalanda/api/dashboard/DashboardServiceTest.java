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
        when(jdbc.<String>query(eq("SELECT unit_name FROM units ORDER BY id"),
                ArgumentMatchers.<NativeRowMapper<String>>any()))
                .thenReturn(List.of("Bengaluru", "Chennai"));
        when(jdbc.<Number>query(contains("LEFT JOIN sbu s ON s.unit_id = u.id"),
                ArgumentMatchers.<NativeRowMapper<Number>>any()))
                .thenReturn(List.of(3, 5));

        DashboardController.ChartData result = new DashboardService(jdbc).employees();

        assertEquals(List.of("Bengaluru", "Chennai"), result.labels());
        assertEquals(List.of(3, 5), result.values());
    }

    @Test
    void returnsCertificationProgramsAndPresentEmployeeCounts() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        when(jdbc.<DashboardController.CertificationSummary>query(
                contains("LOWER(TRIM(pt.type_name)) = 'certification'"),
                ArgumentMatchers.<NativeRowMapper<DashboardController.CertificationSummary>>any()))
                .thenReturn(List.of(
                        new DashboardController.CertificationSummary("Safety Certification", 12),
                        new DashboardController.CertificationSummary("Quality Certification", 0)));

        List<DashboardController.CertificationSummary> result = new DashboardService(jdbc).certifications();

        assertEquals(2, result.size());
        assertEquals("Safety Certification", result.get(0).programName());
        assertEquals(12, result.get(0).peopleCount());
        assertEquals(0, result.get(1).peopleCount());
        verify(jdbc).<DashboardController.CertificationSummary>query(
                ArgumentMatchers.<String>argThat(sql -> sql.contains("COUNT(DISTINCT CASE WHEN UPPER(a.status) = 'PRESENT'")),
                ArgumentMatchers.<NativeRowMapper<DashboardController.CertificationSummary>>any());
    }
}
