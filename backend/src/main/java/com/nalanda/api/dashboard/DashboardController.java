package com.nalanda.api.dashboard;

import java.time.LocalDate;
import java.util.Locale;


/* HTTP adapter for dashboard controller endpoints; validates requests and delegates to the feature service. */
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@RestController
@RequestMapping("/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/summary")
    public DashboardSummary summary(@RequestParam(required = false) Integer year,
            @RequestParam(required = false) String wing) {
        return dashboardService.summary(year, wing);
    }

    @GetMapping("/programs")
    public ChartData programs() {
        return dashboardService.programs();
    }

    @GetMapping("/certifications")
    public long certifications() {
        return dashboardService.certifications();
    }

    @GetMapping("/certifications/details")
    public CertificationDetails certificationDetails() {
        return dashboardService.certificationDetails();
    }

    @PostMapping("/certifications/import")
    public CertificationImportResponse importAllCertifiedEmployees(@RequestPart("file") MultipartFile file) {
        return dashboardService.importAllCertifiedEmployees(file);
    }

    @GetMapping("/certifications/export")
    public ResponseEntity<ByteArrayResource> exportAllCertifiedEmployees(
            @RequestParam(defaultValue = "csv") String format) {
        String normalizedFormat = format == null ? "csv" : format.trim().toLowerCase(Locale.ROOT);
        byte[] content = dashboardService.exportAllCertifiedEmployees(normalizedFormat);
        return certificationDownload(content, "certified-employees." + normalizedFormat, normalizedFormat);
    }

    @PostMapping("/certifications/programs/{programId}/employees")
    public ResponseEntity<Void> addCertifiedEmployee(@PathVariable Long programId,
            @Valid @RequestBody CertificationEmployeeRequest request) {
        dashboardService.addCertifiedEmployee(programId, request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @PostMapping("/certifications/programs/{programId}/employees/import")
    public CertificationImportResponse importCertifiedEmployees(@PathVariable Long programId,
            @RequestPart("file") MultipartFile file) {
        return dashboardService.importCertifiedEmployees(programId, file);
    }

    @GetMapping("/certifications/programs/{programId}/employees/export")
    public ResponseEntity<ByteArrayResource> exportCertifiedEmployees(@PathVariable Long programId,
            @RequestParam(defaultValue = "csv") String format) {
        String normalizedFormat = format == null ? "csv" : format.trim().toLowerCase(Locale.ROOT);
        byte[] content = dashboardService.exportCertifiedEmployees(programId, normalizedFormat);
        String filename = "certified-employees-" + programId + "." + normalizedFormat;
        return certificationDownload(content, filename, normalizedFormat);
    }

    @GetMapping("/certifications/template")
    public ResponseEntity<ByteArrayResource> certificationTemplate(
            @RequestParam(defaultValue = "csv") String format) {
        String normalizedFormat = format == null ? "csv" : format.trim().toLowerCase(Locale.ROOT);
        byte[] content = dashboardService.exportCertificationTemplate(normalizedFormat);
        return certificationDownload(content, "certification-template." + normalizedFormat, normalizedFormat);
    }

    private ResponseEntity<ByteArrayResource> certificationDownload(byte[] content, String filename, String format) {
        MediaType contentType = format.equals("csv")
                ? MediaType.parseMediaType("text/csv")
                : MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        return ResponseEntity.ok()
                .contentType(contentType)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(new ByteArrayResource(content));
    }

    @GetMapping("/attendance")
    public ChartData attendance() {
        return dashboardService.attendance();
    }

    @GetMapping("/nominations")
    public ChartData nominations() {
        return dashboardService.nominations();
    }

    @GetMapping("/employees")
    public ChartData employees() {
        return dashboardService.employees();
    }

    @GetMapping("/faculty")
    public ChartData faculty() {
        return dashboardService.faculty();
    }

    @GetMapping("/halls")
    public ChartData halls() {
        return dashboardService.halls();
    }

    @GetMapping("/training-hours")
    public ChartData trainingHours() {
        return dashboardService.trainingHours();
    }

    @GetMapping("/mandays")
    public ChartData mandays() {
        return dashboardService.mandays();
    }

    @GetMapping("/monthly")
    public ChartData monthly() {
        return dashboardService.monthly();
    }

    @GetMapping("/yearly")
    public ChartData yearly() {
        return dashboardService.yearly();
    }

    public record DashboardSummary(int totalPrograms, int totalEmployees, int totalNominations,
            double averageAttendance, int totalMandays, int totalTrainingHours,
            Integer year, String wing) {

    }

    public record ChartData(java.util.List<String> labels, java.util.List<Number> values) {

    }

    public record CertificationDetails(long totalCertifiedEmployees, long recentlyCertifiedEmployees,
            java.util.List<CertificationProgram> programs) {
    }

    public record CertificationEmployeeRequest(
            @NotBlank @Pattern(regexp = "[0-9]+", message = "Employee ID must contain digits only")
            @Size(max = 20) String employeeId,
            @Size(max = 200) String employeeName) {
    }

    public record CertificationImportResponse(int imported, String message) {
    }

    public record CertificationProgram(Long programId, String certificationName, long certifiedCount,
            long recentlyCertifiedCount,
            java.util.List<CertifiedEmployee> employees) {
    }

    public record CertifiedEmployee(String employeeId, String employeeName, String designation, String belEmail,
            String phone, String sbu, String unit, LocalDate joiningDate, LocalDate lastCertifiedDate,
            java.util.List<Integer> yearsCertified) {
    }

}
