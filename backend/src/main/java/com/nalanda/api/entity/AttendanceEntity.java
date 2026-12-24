
package com.nalanda.api.entity;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.hibernate.annotations.ColumnDefault;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "attendance", uniqueConstraints = @UniqueConstraint(name = "uq_attendance_program_employee_date", columnNames = {
                "program_id", "employee_id", "attendance_date" }))
public class AttendanceEntity {

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        @Column(name = "id", columnDefinition = "BIGINT UNSIGNED")
        private Long id;

        @ManyToOne(fetch = FetchType.LAZY, optional = false)
        @JoinColumn(name = "program_id", nullable = false, foreignKey = @ForeignKey(name = "fk_attendance_program"))
        private ProgramEntity program;

        @ManyToOne(fetch = FetchType.LAZY, optional = false)
        @JoinColumn(name = "employee_id", nullable = false, columnDefinition = "BIGINT UNSIGNED", foreignKey = @ForeignKey(name = "fk_attendance_employee"))
        private EmployeeEntity employee;

        @Column(name = "attendance_date", nullable = false)
        private LocalDate attendanceDate;

        @Column(name = "status", nullable = false, length = 20)
        private String status;

        @Column(name = "hours", precision = 5, scale = 2)
        @ColumnDefault("0.00")
        private BigDecimal hours = BigDecimal.ZERO;

        @Column(name = "remarks", columnDefinition = "TEXT")
        private String remarks;

        @Column(name = "created_at", insertable = false, updatable = false)
        @ColumnDefault("CURRENT_TIMESTAMP")
        private LocalDateTime createdAt;
}
