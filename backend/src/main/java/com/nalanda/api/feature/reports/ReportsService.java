package com.nalanda.api.feature.reports;


/* Business workflows for the reports feature; coordinates persistence and related services. */
import java.nio.charset.StandardCharsets;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.nalanda.api.common.persistence.JpaNativeQuery;
import com.nalanda.api.common.persistence.NativeRow;
import com.nalanda.api.feature.attendance.AttendanceService;
import com.nalanda.api.feature.employees.EmployeesService;
import com.nalanda.api.feature.faculty.FacultyService;
import com.nalanda.api.feature.halls.HallsService;
import com.nalanda.api.feature.nominations.NominationsService;
import com.nalanda.api.feature.programs.ProgramsService;

@Service
public class ReportsService {

    private final ProgramsService programs;
    private final AttendanceService attendance;
    private final NominationsService nominations;
    private final EmployeesService employees;
    private final FacultyService faculty;
    private final HallsService halls;
    private final JpaNativeQuery jdbc;

    public ReportsService(ProgramsService programs, AttendanceService attendance, NominationsService nominations,
                          EmployeesService employees, FacultyService faculty, HallsService halls, JpaNativeQuery jdbc) {
        this.programs = programs;
        this.attendance = attendance;
        this.nominations = nominations;
        this.employees = employees;
        this.faculty = faculty;
        this.halls = halls;
        this.jdbc = jdbc;
    }

    public ReportResponse report(String type, Integer year, Integer month) {
        Map<String, Object> filters = Map.of("year", year == null ? "" : year, "month", month == null ? "" : month);
        return new ReportResponse(type, filters, List.of(), totals());
    }

    public ReportResponse program(Long id) {
        Map<String, Object> totals = new LinkedHashMap<>(programs.reportData(id));
        Map<String, Object> feedback = jdbc.query("""
                SELECT COUNT(*) AS feedback_count, AVG(rating) AS average_rating
                FROM feedback
                WHERE program_id = ?
                """, this::feedbackSummary, id).get(0);
        totals.put("feedbackCount", feedback.get("feedbackCount"));
        totals.put("averageFeedbackRating", feedback.get("averageRating"));
        totals.put("faculty", facultyForProgram(id));
        return new ReportResponse("program", Map.of("programId", id),
                employeesForProgram(id), totals);
    }

    public byte[] export(String type, Integer year, Integer month) {
        ReportResponse report = report(type, year, month);
        String csv = "report,year,month,totalPrograms,totalEmployees,totalNominations\n"
                + report.report() + "," + yearOrBlank(year) + "," + yearOrBlank(month) + ","
                + report.totals().get("totalPrograms") + "," + report.totals().get("totalEmployees") + ","
                + report.totals().get("totalNominations") + "\n";
        return csv.getBytes(StandardCharsets.UTF_8);
    }

    private Map<String, Object> totals() {
        return Map.of(
                "totalPrograms", programs.reportCount(),
                "totalEmployees", employees.reportCount(),
                "totalNominations", nominations.reportCount(),
                "totalAttendanceRecords", attendance.reportCount(),
                "totalFaculty", faculty.reportCount(),
                "totalHalls", halls.reportCount());
    }

    private List<Map<String, Object>> employeesForProgram(Long programId) {
        return jdbc.query("""
                SELECT e.employee_number AS employee_id, e.employee_name, e.designation,
                       u.unit_name,
                       COALESCE(a.attendance_status, 'ABSENT') AS attendance_status,
                       CASE WHEN UPPER(TRIM(COALESCE(a.attendance_status, ''))) = 'PRESENT'
                            THEN p.num_days ELSE 0 END AS mandays,
                       CASE WHEN UPPER(TRIM(COALESCE(a.attendance_status, ''))) = 'PRESENT'
                            THEN p.total_hours ELSE 0 END AS manhours,
                       fb.rating AS feedback_rating, fb.comments AS feedback_comments,
                       pre_result.marks_obtained AS pre_test_marks,
                       pre_test.total_marks AS pre_test_total_marks,
                       pre_result.percentage AS pre_test_percentage,
                       post_result.marks_obtained AS post_test_marks,
                       post_test.total_marks AS post_test_total_marks,
                       post_result.percentage AS post_test_percentage
                FROM programs p
                JOIN (
                    SELECT employee_id FROM nominations WHERE program_id = ?
                    UNION
                    SELECT employee_id FROM attendance WHERE program_id = ?
                    UNION
                    SELECT tr.employee_id FROM tests t
                    JOIN test_results tr ON tr.test_id = t.id
                    WHERE t.program_id = ?
                ) participants ON 1 = 1
                JOIN employees e ON e.employee_number = participants.employee_id
                LEFT JOIN sbu s ON s.id = e.sbu_id
                LEFT JOIN units u ON u.id = s.unit_id
                LEFT JOIN (
                    SELECT employee_id,
                           CASE WHEN SUM(CASE WHEN UPPER(TRIM(status)) = 'PRESENT' THEN 1 ELSE 0 END) > 0
                                THEN 'PRESENT' ELSE MAX(status) END AS attendance_status
                    FROM attendance
                    WHERE program_id = ?
                    GROUP BY employee_id
                ) a ON a.employee_id = e.employee_number
                LEFT JOIN feedback fb
                    ON fb.program_id = p.id AND fb.employee_id = e.employee_number
                LEFT JOIN test_results pre_result ON pre_result.id = (
                    SELECT tr.id
                    FROM tests t
                    JOIN test_results tr ON tr.test_id = t.id
                    WHERE t.program_id = p.id AND UPPER(TRIM(t.test_type)) = 'PRE_TEST'
                      AND tr.employee_id = e.employee_number
                    ORDER BY tr.attempt_date DESC, tr.id DESC
                    LIMIT 1
                )
                LEFT JOIN tests pre_test ON pre_test.id = pre_result.test_id
                LEFT JOIN test_results post_result ON post_result.id = (
                    SELECT tr.id
                    FROM tests t
                    JOIN test_results tr ON tr.test_id = t.id
                    WHERE t.program_id = p.id AND UPPER(TRIM(t.test_type)) = 'POST_TEST'
                      AND tr.employee_id = e.employee_number
                    ORDER BY tr.attempt_date DESC, tr.id DESC
                    LIMIT 1
                )
                LEFT JOIN tests post_test ON post_test.id = post_result.test_id
                WHERE p.id = ?
                ORDER BY e.employee_name, e.employee_number
                """, this::employeeReportRow, programId, programId, programId, programId, programId);
    }

    private Map<String, Object> employeeReportRow(NativeRow row, int rowNumber) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("employeeId", row.getString("employee_id"));
        result.put("employeeName", row.getString("employee_name"));
        result.put("designation", row.getString("designation"));
        result.put("unit", row.getString("unit_name"));
        result.put("attendanceStatus", row.getString("attendance_status"));
        result.put("mandays", row.getInt("mandays"));
        result.put("manhours", decimalValue(row.getString("manhours")));
        result.put("feedbackRating", nullableInteger(row.getString("feedback_rating")));
        result.put("feedbackComments", row.getString("feedback_comments"));
        result.put("preTestMarks", nullableInteger(row.getString("pre_test_marks")));
        result.put("preTestTotalMarks", nullableInteger(row.getString("pre_test_total_marks")));
        result.put("preTestPercentage", decimalValue(row.getString("pre_test_percentage")));
        result.put("postTestMarks", nullableInteger(row.getString("post_test_marks")));
        result.put("postTestTotalMarks", nullableInteger(row.getString("post_test_total_marks")));
        result.put("postTestPercentage", decimalValue(row.getString("post_test_percentage")));
        return result;
    }

    private Map<String, Object> feedbackSummary(NativeRow row, int rowNumber) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("feedbackCount", row.getLong("feedback_count"));
        result.put("averageRating", decimalValue(row.getString("average_rating")));
        return result;
    }

    private List<Map<String, Object>> facultyForProgram(Long programId) {
        return jdbc.query("""
                SELECT f.faculty_name, f.designation, f.organization, pf.faculty_role
                FROM program_faculty pf
                JOIN faculty f ON f.id = pf.faculty_id
                WHERE pf.program_id = ?
                ORDER BY f.faculty_name
                """, (row, rowNumber) -> {
                    Map<String, Object> result = new LinkedHashMap<>();
                    result.put("name", row.getString("faculty_name"));
                    result.put("designation", row.getString("designation"));
                    result.put("organization", row.getString("organization"));
                    result.put("role", row.getString("faculty_role"));
                    return result;
                }, programId);
    }

    private Integer nullableInteger(String value) {
        return value == null ? null : Integer.valueOf(value);
    }

    private BigDecimal decimalValue(String value) {
        return value == null ? null : new BigDecimal(value);
    }

    private String yearOrBlank(Integer value) {
        return value == null ? "" : value.toString();
    }
}