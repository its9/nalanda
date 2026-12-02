-- Stores the employee designations eligible for each program.
CREATE TABLE program_eligible_designations (
    program_id BIGINT NOT NULL,
    designation VARCHAR(100) NOT NULL,
    PRIMARY KEY (program_id, designation),
    CONSTRAINT fk_program_eligible_designation_program
        FOREIGN KEY (program_id) REFERENCES programs(id)
        ON UPDATE CASCADE ON DELETE CASCADE
);
