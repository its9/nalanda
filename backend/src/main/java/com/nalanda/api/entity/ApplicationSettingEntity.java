package com.nalanda.api.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "application_settings")
public class ApplicationSettingEntity {

    @Id
    @Column(length = 100)
    private String scope;

    @Column(name = "settings_json", nullable = false, columnDefinition = "MEDIUMTEXT")
    private String settingsJson;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
