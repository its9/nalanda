package com.nalanda.api.dashboard;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Date;
import java.time.LocalDate;
import java.util.List;

import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentMatchers;
import org.springframework.mock.web.MockMultipartFile;

import com.nalanda.api.common.persistence.JpaNativeQuery;
import com.nalanda.api.common.persistence.NativeRow;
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
        when(jdbc.queryForObject(contains("LOWER(TRIM(tm.program_type)) = 'certification'"),
                eq(Long.class)))
                .thenReturn(12L);

        long result = new DashboardService(jdbc).certifications();

        assertEquals(12, result);
        verify(jdbc).queryForObject(
                ArgumentMatchers.<String>argThat(sql -> sql.contains("COUNT(DISTINCT certification_awards.employee_id)")
                        && sql.contains("FROM program_certifications pc")
                        && sql.contains("UNION ALL")
                        && sql.contains("UPPER(TRIM(p.status)) = 'COMPLETED'")
                        && sql.contains("UPPER(TRIM(a.status)) = 'PRESENT'")),
                eq(Long.class));
    }

    @Test
    void addsEmployeeUsingEmployeeTableNameWhenEmployeeExists() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        when(jdbc.queryForObject(contains("FROM programs p"), eq(Long.class), eq(12L))).thenReturn(1L);
        when(jdbc.queryForObject(contains("FROM employees e"), eq(Boolean.class), eq("1001"))).thenReturn(true);

        new DashboardService(jdbc).addCertifiedEmployee(12L,
                new DashboardController.CertificationEmployeeRequest("001001", "Ignored custom name"));

        verify(jdbc).update(contains("INSERT INTO program_certifications"), eq(12L), eq("1001"), isNull());
    }

    @Test
    void savesOptionalNameForEmployeeIdNotInEmployeeTable() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        when(jdbc.queryForObject(contains("FROM programs p"), eq(Long.class), eq(12L))).thenReturn(1L);
        when(jdbc.queryForObject(contains("FROM employees e"), eq(Boolean.class), eq("9001"))).thenReturn(false);

        new DashboardService(jdbc).addCertifiedEmployee(12L,
                new DashboardController.CertificationEmployeeRequest("9001", "  External Employee  "));

        verify(jdbc).update(contains("INSERT INTO program_certifications"),
                eq(12L), eq("9001"), eq("External Employee"));
    }

    @Test
    void importsCsvCertificationRecordsForTheSelectedProgram() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        when(jdbc.queryForObject(contains("FROM programs p"), eq(Long.class), eq(12L))).thenReturn(1L);
        LocalDate importDate = LocalDate.now();
        MockMultipartFile file = new MockMultipartFile("file", "certifications.csv", "text/csv",
                "employeeId\r\n9001\r\n"
                        .getBytes(StandardCharsets.UTF_8));

        DashboardController.CertificationImportResponse result =
                new DashboardService(jdbc).importCertifiedEmployees(12L, file);

        assertEquals(1, result.imported());
        verify(jdbc).update(contains("INSERT INTO program_certifications"),
                eq(12L), eq("9001"), isNull(), eq(importDate));
    }

    @Test
    void importsExcelCertificationRecordsByProgramName() throws Exception {
        byte[] content;
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Certifications");
            var header = sheet.createRow(0);
            header.createCell(0).setCellValue("programName");
            header.createCell(1).setCellValue("employeeId");
            var employee = sheet.createRow(1);
            employee.createCell(0).setCellValue("Safety Certification");
            employee.createCell(1).setCellValue("9002");
            workbook.write(output);
            content = output.toByteArray();
        }
        LocalDate importDate = LocalDate.now();
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        when(jdbc.<Long>query(contains("FROM programs p"), ArgumentMatchers.<NativeRowMapper<Long>>any(),
                eq("Safety Certification"))).thenReturn(List.of(12L));
        when(jdbc.queryForObject(contains("FROM employees e"), eq(Boolean.class), eq("9002"))).thenReturn(false);
        MockMultipartFile file = new MockMultipartFile("file", "certifications.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", content);

        DashboardController.CertificationImportResponse result =
                new DashboardService(jdbc).importAllCertifiedEmployees(file);

        assertEquals(1, result.imported());
        verify(jdbc).update(contains("INSERT INTO program_certifications"),
                eq(12L), eq("9002"), isNull(), eq(importDate));
    }

    @Test
    void importsRowsForMultipleCertificationProgramsFromOneCsv() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        when(jdbc.<Long>query(contains("FROM programs p"), ArgumentMatchers.<NativeRowMapper<Long>>any(),
                eq("Safety Certification"))).thenReturn(List.of(12L));
        when(jdbc.<Long>query(contains("FROM programs p"), ArgumentMatchers.<NativeRowMapper<Long>>any(),
                eq("Leadership Certification"))).thenReturn(List.of(13L));
        LocalDate importDate = LocalDate.now();
        MockMultipartFile file = new MockMultipartFile("file", "all-certifications.csv", "text/csv",
                ("programName,employeeId,employeeName,certificationDate\r\n"
                        + "Safety Certification,9001,Employee One,2026-02-14\r\n"
                        + "Leadership Certification,9002,,2026-02-15\r\n").getBytes(StandardCharsets.UTF_8));

        DashboardController.CertificationImportResponse result =
                new DashboardService(jdbc).importAllCertifiedEmployees(file);

        assertEquals(2, result.imported());
        verify(jdbc).update(contains("INSERT INTO program_certifications"),
                eq(12L), eq("9001"), isNull(), eq(importDate));
        verify(jdbc).update(contains("INSERT INTO program_certifications"),
                eq(13L), eq("9002"), isNull(), eq(importDate));
    }

    @Test
    void exportsCertificationRecordsAsCsvAndExcel() throws Exception {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        NativeRow employee = certificationRow(12L, "Safety Certification", "1001", LocalDate.of(2026, 2, 14));
        when(jdbc.<DashboardService.CertificationRecord>query(contains("FROM program_certifications pc"),
                ArgumentMatchers.<NativeRowMapper<DashboardService.CertificationRecord>>any()))
                .thenAnswer(invocation -> {
                    NativeRowMapper<DashboardService.CertificationRecord> mapper = invocation.getArgument(1);
                    return List.of(mapper.map(employee, 0));
                });
        DashboardService service = new DashboardService(jdbc);

        String csv = new String(service.exportCertifiedEmployees(12L, "csv"), StandardCharsets.UTF_8);
        assertTrue(csv.contains("programName,employeeId"));
        assertTrue(csv.contains("Safety Certification,1001"));
        String allProgramsCsv = new String(service.exportAllCertifiedEmployees("csv"), StandardCharsets.UTF_8);
        assertTrue(allProgramsCsv.contains("Safety Certification,1001"));

        byte[] excel = service.exportCertifiedEmployees(12L, "xlsx");
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(excel))) {
            assertEquals("programName", workbook.getSheetAt(0).getRow(0).getCell(0).getStringCellValue());
            assertEquals("1001", workbook.getSheetAt(0).getRow(1).getCell(1).getStringCellValue());
        }

        assertEquals("programName,employeeId\r\n",
                new String(service.exportCertificationTemplate("csv"), StandardCharsets.UTF_8));
        try (Workbook workbook = WorkbookFactory.create(
                new ByteArrayInputStream(service.exportCertificationTemplate("xlsx")))) {
            assertEquals("programName", workbook.getSheetAt(0).getRow(0).getCell(0).getStringCellValue());
            assertEquals(0, workbook.getSheetAt(0).getLastRowNum());
        }
    }

    @Test
    void returnsCertificationProgramTotalsRecentCountsAndProgramsWithoutEmployees() {
        JpaNativeQuery jdbc = mock(JpaNativeQuery.class);
        LocalDate recentDate = LocalDate.now().minusDays(1);
        LocalDate oldDate = LocalDate.now().minusDays(40);
        NativeRow recentEmployee = certificationRow(1L, "Safety Certification", "1001", recentDate);
        NativeRow oldEmployee = certificationRow(1L, "Safety Certification", "1002", oldDate);
        NativeRow emptyProgram = certificationRow(2L, "Leadership Certification", null, null);
        when(jdbc.<DashboardService.CertificationRecord>query(contains("FROM program_certifications pc"),
                ArgumentMatchers.<NativeRowMapper<DashboardService.CertificationRecord>>any()))
                .thenAnswer(invocation -> {
                    NativeRowMapper<DashboardService.CertificationRecord> mapper = invocation.getArgument(1);
                    return List.of(mapper.map(emptyProgram, 0), mapper.map(recentEmployee, 1),
                            mapper.map(oldEmployee, 2));
                });

        DashboardController.CertificationDetails result = new DashboardService(jdbc).certificationDetails();

        assertEquals(2, result.totalCertifiedEmployees());
        assertEquals(1, result.recentlyCertifiedEmployees());
        assertEquals(2, result.programs().size());
        assertEquals(0, result.programs().get(0).certifiedCount());
        assertEquals(0, result.programs().get(0).recentlyCertifiedCount());
        assertEquals(List.of(), result.programs().get(0).employees());
        assertEquals(2, result.programs().get(1).certifiedCount());
        assertEquals(1, result.programs().get(1).recentlyCertifiedCount());
        assertEquals(List.of(recentDate.getYear()), result.programs().get(1).employees().get(0).yearsCertified());
        verify(jdbc).query(ArgumentMatchers.<String>argThat(sql -> {
            int attendanceSource = sql.indexOf("FROM attendance a");
            int completedFilter = sql.indexOf("UPPER(TRIM(completed_program.status)) = 'COMPLETED'");
                    int certificationFilter = sql.indexOf(
                            "WHERE LOWER(TRIM(tm.program_type)) = 'certification'");
                    return sql.contains("COALESCE(MAX(awards.certification_date), p.end_date, p.start_date)")
                            && !sql.contains("certification_year")
                    && sql.contains("UNION ALL")
                    && sql.contains("FROM program_certifications pc")
                    && attendanceSource >= 0
                    && completedFilter > attendanceSource
                            && certificationFilter > completedFilter
                            && !sql.contains("program_type_id")
                            && !sql.contains("program_types");
                }),
                ArgumentMatchers.<NativeRowMapper<DashboardService.CertificationRecord>>any());
    }

    private NativeRow certificationRow(Long programId, String programName, String employeeId, LocalDate date) {
        NativeRow row = mock(NativeRow.class);
        when(row.getLong("program_id")).thenReturn(programId);
        when(row.getString("certification_name")).thenReturn(programName);
        when(row.getDate("certification_date")).thenReturn(date == null ? null : Date.valueOf(date));
        when(row.getDate("joining_date")).thenReturn(null);
        when(row.getString("employee_id")).thenReturn(employeeId);
        when(row.getString("employee_name")).thenReturn(employeeId == null ? null : "Employee " + employeeId);
        when(row.getString("designation")).thenReturn(null);
        when(row.getString("bel_email")).thenReturn(null);
        when(row.getString("phone")).thenReturn(null);
        when(row.getString("sbu_name")).thenReturn(null);
        when(row.getString("unit_name")).thenReturn(null);
        return row;
    }
}
