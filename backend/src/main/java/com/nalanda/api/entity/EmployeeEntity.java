package com.nalanda.api.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.hibernate.annotations.ColumnDefault;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "employees", uniqueConstraints = @UniqueConstraint(name = "uq_employees_bel_email", columnNames = "bel_email"))
public class EmployeeEntity {

        @Id
        @Column(name = "employee_number", nullable = false, columnDefinition = "BIGINT UNSIGNED")
        private Long employeeNumber;

        @Column(name = "employee_name", nullable = false, length = 100)
        private String employeeName;

        @ManyToOne(fetch = FetchType.LAZY, optional = false)
        @JoinColumn(name = "sbu_id", nullable = false, foreignKey = @ForeignKey(name = "fk_employee_sbu"))
        private SbuEntity sbu;

        @Column(name = "designation", length = 100)
        private String designation;

        @Column(name = "bel_email", length = 100)
        private String belEmail;

        @Column(name = "personal_email", length = 100)
        private String personalEmail;

        @Column(name = "phone", length = 20)
        private String phone;

        @Column(name = "internal_phone_number", length = 20)
        private String internalPhoneNumber;

        @Column(name = "joining_date")
        private LocalDate joiningDate;

        @Column(name = "gender", nullable = false, length = 20)
        @ColumnDefault("'NOT_PREFERRED'")
        private String gender = "NOT_PREFERRED";

        // @Column(name = "status", length = 20)
        // @ColumnDefault("'ACTIVE'")
        // private String status = "ACTIVE";
        @Column(name = "status", nullable = false, length = 20)
        @ColumnDefault("'ACTIVE'")
        private String status = "ACTIVE";

        @Column(name = "created_at", insertable = false, updatable = false)
        @ColumnDefault("CURRENT_TIMESTAMP")
        private LocalDateTime createdAt;
}
