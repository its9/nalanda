// package com.nalanda.api.entity;

// import java.math.BigDecimal;
// import java.time.LocalDate;
// import java.time.LocalDateTime;

// import org.hibernate.annotations.ColumnDefault;

// import jakarta.persistence.Column;
// import jakarta.persistence.Entity;
// import jakarta.persistence.FetchType;
// import jakarta.persistence.ForeignKey;
// import jakarta.persistence.GeneratedValue;
// import jakarta.persistence.GenerationType;
// import jakarta.persistence.Id;
// import jakarta.persistence.JoinColumn;
// import jakarta.persistence.ManyToOne;
// import jakarta.persistence.Table;

// @Entity
// @Table(name = "programs")
// public class ProgramEntity {

//     @Id
//     @GeneratedValue(strategy = GenerationType.IDENTITY)
//     @Column(name = "id", columnDefinition = "BIGINT UNSIGNED")
//     private Long id;

//     @Column(name = "batch_number", nullable = false, length = 50)
//     private String batchNumber;

//     // @Column(name = "program_code", unique = true, length = 50)
//     // private String programCode;
//     @Column(name = "program_code", nullable = false, unique = true, length = 50)
//     private String programCode;

//     @Column(name = "program_name", nullable = false, length = 200)
//     private String programName;

//     @ManyToOne(fetch = FetchType.LAZY, optional = false)
//     @JoinColumn(name = "program_type_id", nullable = false, foreignKey = @ForeignKey(name = "fk_program_type"))

//     @Column(name = "start_date")
//     private LocalDate startDate;

//     @Column(name = "end_date")
//     private LocalDate endDate;

//     @Column(name = "num_days", nullable = false)
//     @ColumnDefault("0")
//     private Integer numberOfDays = 0;

//     @Column(name = "total_hours", precision = 8, scale = 2)
//     @ColumnDefault("0.00")
//     private BigDecimal totalHours = BigDecimal.ZERO;
//     @Column(name = "description", columnDefinition = "TEXT")
//     private String description;

//     @Column(name = "status", nullable = false, length = 20)
//     @ColumnDefault("'PLANNED'")
//     private String status = "PLANNED";

//     @ManyToOne(fetch = FetchType.LAZY)
//     @JoinColumn(name = "created_by", foreignKey = @ForeignKey(name = "fk_program_created_by"))

//     @ManyToOne(fetch = FetchType.LAZY)
//     @JoinColumn(name = "training_id", foreignKey = @ForeignKey(name = "fk_program_training"))

//     @Column(name = "created_at", insertable = false, updatable = false)
//     @ColumnDefault("CURRENT_TIMESTAMP")
//     private LocalDateTime createdAt;
// }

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

@Entity
@Table(name = "programs")
public class ProgramEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id", columnDefinition = "BIGINT UNSIGNED")
    private Long id;

    @Column(name = "batch_number", nullable = false, length = 50)
    private String batchNumber;

    @Column(name = "program_code", nullable = false, unique = true, length = 50)
    private String programCode;

    @Column(name = "program_name", nullable = false, length = 200)
    private String programName;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "program_type_id", nullable = false, foreignKey = @ForeignKey(name = "fk_program_type"))
    private ProgramTypeEntity programType;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "end_date")
    private LocalDate endDate;

    @Column(name = "num_days", nullable = false)
    @ColumnDefault("0")
    private Integer numberOfDays = 0;

    @Column(name = "total_hours", precision = 8, scale = 2)
    @ColumnDefault("0.00")
    private BigDecimal totalHours = BigDecimal.ZERO;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "status", nullable = false, length = 20)
    @ColumnDefault("'PLANNED'")
    private String status = "PLANNED";

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by", foreignKey = @ForeignKey(name = "fk_program_created_by"))
    private UserEntity createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "training_id", foreignKey = @ForeignKey(name = "fk_program_training"))
    private TrainingMasterEntity training;

    @Column(name = "created_at", insertable = false, updatable = false)
    @ColumnDefault("CURRENT_TIMESTAMP")
    private LocalDateTime createdAt;
}
