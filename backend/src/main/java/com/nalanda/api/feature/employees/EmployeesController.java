package com.nalanda.api.feature.employees;


/* HTTP adapter for employees endpoints; validates requests and delegates to the feature service. */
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.nalanda.api.feature.attendance.AttendanceListResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/employees")
public class EmployeesController {

    private final EmployeesService service;

    public EmployeesController(EmployeesService service) {
        this.service = service;
    }

    @GetMapping
    public EmployeeListResponse list(@RequestParam(required = false) String department,
                                     @RequestParam(required = false) String unit) {
        return service.list(department, unit);
    }

    @GetMapping("/{employeeId}")
    public EmployeeResponse get(@PathVariable String employeeId) {
        return service.get(employeeId);
    }

    @PostMapping
    public ResponseEntity<EmployeeResponse> create(@Valid @RequestBody EmployeeRequest request) {
        return ResponseEntity.status(201).body(service.create(request));
    }

    @PutMapping("/{employeeId}")
    public EmployeeResponse update(@PathVariable String employeeId, @Valid @RequestBody EmployeeRequest request) {
        return service.update(employeeId, request);
    }

    @DeleteMapping("/{employeeId}")
    public ResponseEntity<Void> delete(@PathVariable String employeeId) {
        service.delete(employeeId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/search")
    public EmployeeListResponse search(@RequestParam(required = false) String name,
                                       @RequestParam(required = false) String employeeId) {
        return service.search(name, employeeId);
    }

    @GetMapping("/options")
    public EmployeeOptionsResponse options() {
        return service.options();
    }

    @GetMapping("/{employeeId}/programs")
    public EmployeeListResponse programs(@PathVariable String employeeId) {
        return service.programs(employeeId);
    }

    @GetMapping("/{employeeId}/nominations")
    public EmployeeListResponse nominations(@PathVariable String employeeId) {
        return service.nominations(employeeId);
    }

    @GetMapping("/{employeeId}/attendance")
    public AttendanceListResponse attendance(@PathVariable String employeeId) {
        return service.attendanceRecords(employeeId);
    }

    @GetMapping("/{employeeId}/certificates")
    public EmployeeListResponse certificates(@PathVariable String employeeId) {
        return service.certificates(employeeId);
    }

    @GetMapping("/{employeeId}/training-history")
    public AttendanceListResponse trainingHistory(@PathVariable String employeeId) {
        return service.trainingHistory(employeeId);
    }

    @PostMapping("/import")
    public EmployeeImportResponse importEmployees(@RequestPart("file") MultipartFile file) {
        return service.importFile(file);
    }

    @GetMapping("/export")
    public ResponseEntity<ByteArrayResource> export() {
        return download(service.export(), "employees.csv");
    }

    @GetMapping("/template")
    public ResponseEntity<ByteArrayResource> template() {
        return download(service.template(), "employees-template.csv");
    }

    private ResponseEntity<ByteArrayResource> download(byte[] content, String filename) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=" + filename)
                .body(new ByteArrayResource(content));
    }
}