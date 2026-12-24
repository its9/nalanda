package com.nalanda.api.feature.trainingmaster;

import java.io.ByteArrayOutputStream;
import java.io.IOException;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/training-master")
public class TrainingMasterController {

    private final TrainingMasterService service;

    public TrainingMasterController(TrainingMasterService service) {
        this.service = service;
    }

    @GetMapping
    public TrainingMasterListResponse list() {
        return service.list();
    }

    @GetMapping("/export.xlsx")
    public ResponseEntity<ByteArrayResource> exportExcel() {
        try (Workbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Training Master");
            String[] headers = {"Training Code", "Training Name", "Program Type", "Description", "Repeat After (Years)", "Active"};
            Row header = sheet.createRow(0);
            for (int column = 0; column < headers.length; column++) {
                header.createCell(column).setCellValue(headers[column]);
            }
            int rowIndex = 1;
            for (TrainingMasterResponse training : service.list().items()) {
                Row row = sheet.createRow(rowIndex++);
                row.createCell(0).setCellValue(training.code());
                row.createCell(1).setCellValue(training.name());
                row.createCell(2).setCellValue(training.programType() == null ? "" : training.programType());
                row.createCell(3).setCellValue(training.description() == null ? "" : training.description());
                row.createCell(4).setCellValue(training.repeatAfterYears() == null ? "" : training.repeatAfterYears().toString());
                row.createCell(5).setCellValue(training.active() ? "TRUE" : "FALSE");
            }
            for (int column = 0; column < headers.length; column++) {
                sheet.autoSizeColumn(column);
            }
            workbook.write(output);
            return ResponseEntity.ok()
                    .contentType(MediaType.parseMediaType(
                            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=training-master.xlsx")
                    .body(new ByteArrayResource(output.toByteArray()));
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to export Training Master workbook", exception);
        }
    }

    @PostMapping
    public ResponseEntity<TrainingMasterResponse> create(@Valid @RequestBody TrainingMasterRequest request) {
        return ResponseEntity.status(201).body(service.create(request));
    }

    @PutMapping("/{id}")
    public TrainingMasterResponse update(@PathVariable Long id,
            @Valid @RequestBody TrainingMasterRequest request) {
        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
