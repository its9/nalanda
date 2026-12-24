package com.nalanda.api.feature.trainingmaster;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;

class TrainingMasterControllerTest {

    @Test
    void exportsTrainingMasterRecordsAsExcelWorkbook() throws Exception {
        TrainingMasterService service = mock(TrainingMasterService.class);
        when(service.list()).thenReturn(new TrainingMasterListResponse(
                List.of(new TrainingMasterResponse(1L, "TM-1", "Safety", "Annual course", 3, true,
                        "Certification")), 1));
        TrainingMasterController controller = new TrainingMasterController(service);

        var response = controller.exportExcel();

        assertEquals(200, response.getStatusCode().value());
        assertNotNull(response.getBody());
        try (var workbook = WorkbookFactory.create(response.getBody().getInputStream())) {
            var sheet = workbook.getSheetAt(0);
            assertEquals("Training Code", sheet.getRow(0).getCell(0).getStringCellValue());
            assertEquals("TM-1", sheet.getRow(1).getCell(0).getStringCellValue());
            assertEquals("Safety", sheet.getRow(1).getCell(1).getStringCellValue());
            assertEquals("Program Type", sheet.getRow(0).getCell(2).getStringCellValue());
            assertEquals("Certification", sheet.getRow(1).getCell(2).getStringCellValue());
        }
    }
}
