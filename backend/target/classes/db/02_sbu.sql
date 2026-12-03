-- Creates the SBUs associated with business Units.
CREATE TABLE sbu (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    unit_id BIGINT NOT NULL,
    sbu_code VARCHAR(20) NOT NULL,
    sbu_name VARCHAR(100) NOT NULL,
    description TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_sbu_unit FOREIGN KEY (unit_id) REFERENCES units(id) ON UPDATE CASCADE ON DELETE RESTRICT,
    UNIQUE (unit_id, sbu_code),
    UNIQUE (unit_id, sbu_name)
);
