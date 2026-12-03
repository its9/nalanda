package com.nalanda.api.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "program_folders")
public class ProgramFolderEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "program_id", nullable = false, unique = true)
    private Long programId;

    @Column(name = "folder_path", nullable = false, length = 500)
    private String folderPath;

    @Column(name = "created_at")
    private LocalDateTime createdAt;
}
