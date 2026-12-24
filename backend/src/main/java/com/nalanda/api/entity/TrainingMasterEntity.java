package com.nalanda.api.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.ColumnDefault;

@Entity
@Table(name = "training_master")
public class TrainingMasterEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "training_id")
    private Long trainingId;

    @Column(name = "training_code", nullable = false, unique = true, length = 50)
    private String trainingCode;

    @Column(name = "training_name", nullable = false, length = 200)
    private String trainingName;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "repeat_after_years")
    private Integer repeatAfterYears;

    @Column(name = "program_type", length = 50)
    private String programType;

    @Column(name = "is_active")
    @ColumnDefault("1")
    private Boolean isActive = true;

    @Column(name = "created_at", insertable = false, updatable = false)
    @ColumnDefault("CURRENT_TIMESTAMP")
    private LocalDateTime createdAt;
}
