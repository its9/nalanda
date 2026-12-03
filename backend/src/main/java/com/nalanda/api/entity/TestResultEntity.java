package com.nalanda.api.entity;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "test_results")
public class TestResultEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "test_id", nullable = false)
    private Long testId;

    @Column(name = "employee_id", nullable = false)
    private Long employeeId;

    @Column(name = "marks_obtained", nullable = false)
    private Integer marksObtained;

    private BigDecimal percentage;
    private String result;

    @Column(name = "attempt_date")
    private LocalDate attemptDate;
}
