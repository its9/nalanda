
package com.nalanda.api.entity;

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
@Table(name = "nominations", uniqueConstraints = @UniqueConstraint(name = "uq_nominations_program_employee", columnNames = {
                "program_id", "employee_id" }))
public class NominationEntity {

        @Id
        @GeneratedValue(strategy = GenerationType.IDENTITY)
        @Column(name = "id", columnDefinition = "BIGINT UNSIGNED")
        private Long id;

        @ManyToOne(fetch = FetchType.LAZY, optional = false)
        @JoinColumn(name = "program_id", nullable = false, foreignKey = @ForeignKey(name = "fk_nominations_program"))
        private ProgramEntity program;

        @ManyToOne(fetch = FetchType.LAZY, optional = false)
        @JoinColumn(name = "employee_id", nullable = false, columnDefinition = "BIGINT UNSIGNED", foreignKey = @ForeignKey(name = "fk_nominations_employee"))
        private EmployeeEntity employee;

        @Column(name = "nomination_date", nullable = false)
        private LocalDate nominationDate;

        @Column(name = "status", length = 20)
        @ColumnDefault("'NOMINATED'")
        private String status = "NOMINATED";

        @Column(name = "remarks", columnDefinition = "TEXT")
        private String remarks;

        @Column(name = "created_at", insertable = false, updatable = false)
        @ColumnDefault("CURRENT_TIMESTAMP")
        private LocalDateTime createdAt;
}
