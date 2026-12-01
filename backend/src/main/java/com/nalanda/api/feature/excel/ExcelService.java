package com.nalanda.api.feature.excel;

/* Business workflows for the excel feature; coordinates persistence and related services. */
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.DateUtil;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import com.nalanda.api.feature.programs.ProgramImportRow;
import com.nalanda.api.feature.programs.ProgramsService;

@Service
public class ExcelService {

    private static final String[] PROGRAM_HEADERS = {
        "batchNumber", "code", "name", "coordinator", "unit", "hall", "type", "status",
        "startDate", "endDate", "hoursPerDay"
    };
    private static final Map<String, String[]> TEMPLATE_HEADERS = new LinkedHashMap<>();

    static {
        TEMPLATE_HEADERS.put("employees", new String[] {"employeeId", "name", "department", "wing", "email", "phone"});
        TEMPLATE_HEADERS.put("programs", PROGRAM_HEADERS);
        TEMPLATE_HEADERS.put("nominations", new String[] {"nominationId", "programId", "employeeId", "status", "remarks"});
        TEMPLATE_HEADERS.put("attendance", new String[] {"programId", "employeeId", "date", "status", "hours"});
        TEMPLATE_HEADERS.put("reports", new String[] {"programId", "programName", "reportType", "generatedAt", "summary"});
    }

    private final ProgramsService programsService;

    public ExcelService(ProgramsService programsService) {
        this.programsService = programsService;
    }

    public ExcelImportResponse importData(String source, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Select a non-empty file to import");
        }
        if ("programs".equals(normalize(source))) {
            return importPrograms(file);
        }
        return new ExcelImportResponse(1, source, "Excel file accepted for " + source);
    }

    private ExcelImportResponse importPrograms(MultipartFile file) {
        List<List<String>> rows;
        try {
            String filename = file.getOriginalFilename();
            if (filename != null && filename.toLowerCase(Locale.ROOT).endsWith(".csv")) {
                rows = parseCsv(new String(file.getBytes(), StandardCharsets.UTF_8));
            } else {
                rows = readWorkbook(file);
            }
        } catch (IOException | RuntimeException exception) {
            if (exception instanceof IllegalArgumentException argumentException) {
                throw argumentException;
            }
            throw new IllegalArgumentException("Unable to read the program file: " + exception.getMessage(), exception);
        }

        if (rows.isEmpty()) {
            throw new IllegalArgumentException("The program file is empty");
        }
        Map<String, Integer> columns = columnIndexes(rows.get(0));
        if (!columns.containsKey("code") || !columns.containsKey("name")) {
            throw new IllegalArgumentException("Program file must include code and name columns");
        }

        int imported = 0;
        for (int index = 1; index < rows.size(); index++) {
            List<String> values = rows.get(index);
            if (values.stream().allMatch(String::isBlank)) continue;
            try {
                programsService.importProgram(toProgramRow(columns, values));
                imported++;
            } catch (RuntimeException exception) {
                throw new IllegalArgumentException("Invalid program at row " + (index + 1) + ": "
                        + exception.getMessage(), exception);
            }
        }
        return new ExcelImportResponse(imported, "programs", imported + " programs imported successfully");
    }

    public String importType(String source) {
        return source == null ? "unknown" : source.toLowerCase();
    }

    public byte[] template(String source) {
        String normalized = normalize(source);
        String[] headers = TEMPLATE_HEADERS.getOrDefault(normalized, new String[] {"id", "name"});
        String csv = String.join(",", headers) + System.lineSeparator();
        return csv.getBytes(StandardCharsets.UTF_8);
    }

    public byte[] export(String source) {
        String normalized = normalize(source);
        if ("programs".equals(normalized)) {
            List<List<String>> rows = programsService.exportRows().stream()
                    .map(program -> List.of(
                            csvValue(program.batchNumber()), csvValue(program.code()), csvValue(program.name()),
                            csvValue(program.coordinator()), csvValue(program.unit()), csvValue(program.hall()),
                            csvValue(program.type()), csvValue(program.status()), csvValue(program.startDate()),
                            csvValue(program.endDate()), csvValue(program.hoursPerDay() == null || program.hoursPerDay() < 1
                                    ? 8 : program.hoursPerDay())))
                    .toList();
            return toCsv(List.of(PROGRAM_HEADERS), rows).getBytes(StandardCharsets.UTF_8);
        }
        String[] headers = TEMPLATE_HEADERS.getOrDefault(normalized, new String[] {"id", "name"});
        return (String.join(",", headers) + System.lineSeparator()).getBytes(StandardCharsets.UTF_8);
    }

    private List<List<String>> readWorkbook(MultipartFile file) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            if (workbook.getNumberOfSheets() == 0) return List.of();
            var sheet = workbook.getSheetAt(0);
            Row header = sheet.getRow(sheet.getFirstRowNum());
            if (header == null) return List.of();
            DataFormatter formatter = new DataFormatter(Locale.ROOT);
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            List<List<String>> rows = new ArrayList<>();
            rows.add(readWorkbookRow(header, header.getLastCellNum(), formatter, evaluator));
            for (int rowIndex = header.getRowNum() + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row != null) rows.add(readWorkbookRow(row, header.getLastCellNum(), formatter, evaluator));
            }
            return rows;
        }
    }

    private List<String> readWorkbookRow(Row row, int columnCount, DataFormatter formatter, FormulaEvaluator evaluator) {
        List<String> values = new ArrayList<>(columnCount);
        for (int index = 0; index < columnCount; index++) {
            Cell cell = row.getCell(index);
            String value = "";
            if (cell != null && cell.getCellType() == org.apache.poi.ss.usermodel.CellType.NUMERIC
                    && DateUtil.isCellDateFormatted(cell)) {
                value = DateUtil.getLocalDateTime(cell.getNumericCellValue()).toLocalDate().toString();
            } else if (cell != null) {
                value = formatter.formatCellValue(cell, evaluator).trim();
            }
            values.add(value);
        }
        return values;
    }

    private ProgramImportRow toProgramRow(Map<String, Integer> columns, List<String> values) {
        String code = value(columns, values, "code");
        String name = value(columns, values, "name");
        if (code.isBlank() || name.isBlank()) {
            throw new IllegalArgumentException("code and name are required");
        }
        String batchNumber = value(columns, values, "batchnumber");
        if (batchNumber.isBlank()) batchNumber = code;
        String type = value(columns, values, "type");
        if (type.isBlank()) type = "INTERNAL";
        String status = value(columns, values, "status");
        if (status.isBlank()) status = "PLANNED";
        int hoursPerDay = 8;
        String hoursValue = value(columns, values, "hoursperday");
        if (!hoursValue.isBlank()) {
            try {
                hoursPerDay = new BigDecimal(hoursValue).intValueExact();
            } catch (NumberFormatException | ArithmeticException exception) {
                throw new IllegalArgumentException("hoursPerDay must be a whole number");
            }
        }
        if (hoursPerDay < 1) throw new IllegalArgumentException("hoursPerDay must be greater than zero");

        return new ProgramImportRow(batchNumber, code, name, value(columns, values, "coordinator"),
                value(columns, values, "unit"), value(columns, values, "hall"),
                type.toUpperCase(Locale.ROOT), status.toUpperCase(Locale.ROOT),
                dateValue(value(columns, values, "startdate")),
                dateValue(value(columns, values, "enddate")), hoursPerDay);
    }

    private LocalDate dateValue(String value) {
        return value.isBlank() ? null : LocalDate.parse(value);
    }

    private Map<String, Integer> columnIndexes(List<String> headers) {
        Map<String, Integer> columns = new LinkedHashMap<>();
        for (int index = 0; index < headers.size(); index++) {
            String normalized = normalizeHeader(headers.get(index));
            switch (normalized) {
                case "programcode", "programid" -> normalized = "code";
                case "programname" -> normalized = "name";
                case "wing" -> normalized = "unit";
                case "programtype" -> normalized = "type";
                case "programstatus" -> normalized = "status";
                case "batchno", "batch" -> normalized = "batchnumber";
                case "hoursday", "hoursperday" -> normalized = "hoursperday";
                default -> { }
            }
            columns.put(normalized, index);
        }
        return columns;
    }

    private String value(Map<String, Integer> columns, List<String> values, String name) {
        Integer index = columns.get(name);
        return index == null || index >= values.size() ? "" : values.get(index).trim();
    }

    private List<List<String>> parseCsv(String csv) {
        String content = csv.startsWith("\uFEFF") ? csv.substring(1) : csv;
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < content.length(); index++) {
            char character = content.charAt(index);
            if (quoted) {
                if (character == '"' && index + 1 < content.length() && content.charAt(index + 1) == '"') {
                    field.append('"');
                    index++;
                } else if (character == '"') {
                    quoted = false;
                } else {
                    field.append(character);
                }
            } else if (character == '"' && field.isEmpty()) {
                quoted = true;
            } else if (character == ',') {
                row.add(field.toString());
                field.setLength(0);
            } else if (character == '\n' || character == '\r') {
                row.add(field.toString());
                field.setLength(0);
                if (!row.stream().allMatch(String::isBlank)) rows.add(row);
                row = new ArrayList<>();
                if (character == '\r' && index + 1 < content.length() && content.charAt(index + 1) == '\n') index++;
            } else {
                field.append(character);
            }
        }
        if (quoted) throw new IllegalArgumentException("The CSV file contains an unterminated quoted field");
        if (!row.isEmpty() || !field.isEmpty()) {
            row.add(field.toString());
            if (!row.stream().allMatch(String::isBlank)) rows.add(row);
        }
        return rows;
    }

    private String toCsv(List<String> headers, List<List<String>> rows) {
        return java.util.stream.Stream.concat(java.util.stream.Stream.of(headers), rows.stream())
                .map(row -> row.stream().map(this::escapeCsv).collect(Collectors.joining(",")))
                .collect(Collectors.joining(System.lineSeparator(), "", System.lineSeparator()));
    }

    private String escapeCsv(String value) {
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private String csvValue(Object value) {
        return value == null ? "" : value.toString();
    }

    private String normalizeHeader(String header) {
        return header.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private String normalize(String source) {
        return source == null ? "employees" : source.toLowerCase(Locale.ROOT);
    }
}
