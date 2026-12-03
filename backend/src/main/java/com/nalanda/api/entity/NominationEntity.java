package com.nalanda.api.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "nominations")
public class NominationEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "program_id", nullable = false)
    private Long programId;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "nomination_date", nullable = false)
    private LocalDate nominationDate;

    private String status;
    private String remarks;

    @Column(name = "created_at")
    private LocalDateTime createdAt;
}
