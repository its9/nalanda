package com.nalanda.api.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.nalanda.api.entity.NominationEntity;

public interface NominationRepository
        extends JpaRepository<NominationEntity, Long> {

    @Query(value = """
            SELECT
                e.employee_number AS employeeId,
                e.employee_name AS employeeName,
                a.attendance_date AS attendanceDate,
                a.status AS attendanceStatus,
                p.program_name AS programName
            FROM nominations n
            JOIN employees e
                ON e.employee_number = n.employee_id
            JOIN programs p
                ON p.id = n.program_id
            LEFT JOIN attendance a
                ON a.program_id = p.id
                AND a.employee_id = e.employee_number
            WHERE p.training_id = :trainingId
              AND p.id <> :currentProgramId
            ORDER BY e.employee_name, a.attendance_date DESC
            """, nativeQuery = true)
    List<Object[]> findPreviousTrainingHistory(
            @Param("trainingId") Long trainingId,
            @Param("currentProgramId") Long currentProgramId
    );
}
