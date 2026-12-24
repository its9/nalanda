package com.nalanda.api.feature.excel;


/* Focused tests for the excel behavior and validation. */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.io.ByteArrayOutputStream;

import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import com.nalanda.api.feature.programs.ProgramImportRow;
import com.nalanda.api.feature.programs.ProgramsService;

class ExcelServiceTest {

    private ProgramsService programsService;
    private ExcelService service;

    @BeforeEach
    void setUp() {
        programsService = org.mockito.Mockito.mock(ProgramsService.class);
        service = new ExcelService(programsService);
    }

    @Test
    void templateAndExportContainProgramData() {
        when(programsService.exportRows()).thenReturn(List.of(new ProgramImportRow("B-1", "P-1",
                "Quality, Safety", "Coordinator", "Quality", "Main Hall", "INTERNAL", "PLANNED",
                null, null, 8)));

        byte[] employeesTemplate = service.template("employees");
        byte[] programTemplate = service.template("programs");
        byte[] programExport = service.export("programs");

        assertTrue(new String(employeesTemplate).contains("employeeId"));
        assertTrue(new String(programTemplate).contains("batchNumber,code,name"));
        assertTrue(new String(programExport).contains("\"Quality, Safety\""));
        assertTrue(new String(programExport).contains("P-1"));
        assertEquals("employees", service.importType("employees"));
    }

    @Test
    void importsProgramsFromCsv() {
        MockMultipartFile file = new MockMultipartFile("file", "programs.csv", "text/csv",
                ("batchNumber,code,name,type,status,startDate,endDate,hoursPerDay\n"
                + "B-2,P-2,\"New, Program\",INTERNAL,SCHEDULED,2026-12-01,2026-12-02,6\n")
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));

        ExcelImportResponse result = service.importData("programs", file);

        assertEquals(1, result.imported());
        verify(programsService).importProgram(new ProgramImportRow("B-2", "P-2", "New, Program", "",
                "", "", "INTERNAL", "SCHEDULED", LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 2), 6));
    }

    @Test
    void importsProgramsFromExcelWorkbook() throws Exception {
        byte[] content;
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Programs");
            var header = sheet.createRow(0);
            String[] headers = {"batchNumber", "code", "name", "type", "status", "startDate", "endDate"};
            for (int index = 0; index < headers.length; index++) header.createCell(index).setCellValue(headers[index]);
            var program = sheet.createRow(1);
            program.createCell(0).setCellValue("B-3");
            program.createCell(1).setCellValue("P-3");
            program.createCell(2).setCellValue("Excel Program");
            program.createCell(3).setCellValue("INTERNAL");
            program.createCell(4).setCellValue("SCHEDULED");
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd"));
            var startDate = program.createCell(5);
            startDate.setCellValue(DateUtil.getExcelDate(LocalDate.of(2026, 12, 1).atStartOfDay()));
            startDate.setCellStyle(dateStyle);
            var endDate = program.createCell(6);
            endDate.setCellValue(DateUtil.getExcelDate(LocalDate.of(2026, 12, 2).atStartOfDay()));
            endDate.setCellStyle(dateStyle);
            workbook.write(output);
            content = output.toByteArray();
        }
        MockMultipartFile file = new MockMultipartFile("file", "programs.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", content);

        service.importData("programs", file);

        verify(programsService).importProgram(new ProgramImportRow("B-3", "P-3", "Excel Program", "",
                "", "", "INTERNAL", "SCHEDULED", LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 2), 8));
    }

    @Test
    void previewsTrainingMasterRowsFromCsv() {
        MockMultipartFile file = new MockMultipartFile("file", "training-master.csv", "text/csv",
                ("Training Code,Training Name,Program Type,Description,Repeat After (Years),Active\n"
                + "TM-1,Safety,Certification,Annual course,3,TRUE\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertEquals(List.of(
                List.of("Training Code", "Training Name", "Program Type", "Description", "Repeat After (Years)", "Active"),
                List.of("TM-1", "Safety", "Certification", "Annual course", "3", "TRUE")),
                service.previewTrainingMaster(file));
    }

    @Test
    void previewsTrainingMasterRowsFromExcelWorkbook() throws Exception {
        byte[] content;
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Training Master");
            var header = sheet.createRow(0);
            String[] headers = {"Training Code", "Training Name", "Program Type", "Description", "Repeat After (Years)", "Active"};
            for (int index = 0; index < headers.length; index++) header.createCell(index).setCellValue(headers[index]);
            var training = sheet.createRow(1);
            training.createCell(0).setCellValue("TM-2");
            training.createCell(1).setCellValue("Electrical Safety");
            training.createCell(2).setCellValue("Certification");
            training.createCell(3).setCellValue("Annual course");
            training.createCell(4).setCellValue(3);
            training.createCell(5).setCellValue("Active");
            workbook.write(output);
            content = output.toByteArray();
        }
        MockMultipartFile file = new MockMultipartFile("file", "training-master.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", content);

        assertEquals(List.of(
                List.of("Training Code", "Training Name", "Program Type", "Description", "Repeat After (Years)", "Active"),
                List.of("TM-2", "Electrical Safety", "Certification", "Annual course", "3", "Active")),
                service.previewTrainingMaster(file));
    }
}
