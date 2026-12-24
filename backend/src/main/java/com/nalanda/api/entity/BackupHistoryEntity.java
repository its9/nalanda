package com.nalanda.api.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "backup_history")
public class BackupHistoryEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "backup_date")
    private LocalDateTime backupDate;

    @Column(name = "backup_path", nullable = false, length = 500)
    private String backupPath;

    @Column(name = "file_size")
    private Long fileSize;

    @Column(name = "created_by")
    private Long createdBy;

    private String status;
    private String remarks;
}
