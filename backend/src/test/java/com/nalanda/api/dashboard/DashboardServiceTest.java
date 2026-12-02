package com.nalanda.api.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.mockito.ArgumentMatchers;

class DashboardServiceTest {

    @Test
    void returnsCertificationProgramsAndPresentEmployeeCounts() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.<DashboardController.CertificationSummary>query(
                contains("LOWER(TRIM(pt.type_name)) = 'certification'"),
                ArgumentMatchers.<RowMapper<DashboardController.CertificationSummary>>any()))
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
                ArgumentMatchers.<RowMapper<DashboardController.CertificationSummary>>any());
    }
}
