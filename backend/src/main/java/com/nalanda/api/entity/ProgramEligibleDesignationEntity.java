
package com.nalanda.api.entity;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "program_eligible_designations")
public class ProgramEligibleDesignationEntity {

    @EmbeddedId
    private Id id;

    @Embeddable
    public static class Id implements Serializable {

        private static final long serialVersionUID = 1L;

        @Column(name = "program_id", nullable = false)
        private Long programId;

        @Column(name = "designation", nullable = false, length = 100)
        private String designation;

        public Id() {
        }

        public Id(Long programId, String designation) {
            this.programId = programId;
            this.designation = designation;
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }

            if (!(other instanceof Id)) {
                return false;
            }

            Id id = (Id) other;

            return Objects.equals(programId, id.programId)
                    && Objects.equals(designation, id.designation);
        }

        @Override
        public int hashCode() {
            return Objects.hash(programId, designation);
        }
    }

    public ProgramEligibleDesignationEntity() {
    }

    public ProgramEligibleDesignationEntity(Long programId, String designation) {
        this.id = new Id(programId, designation);
    }
}
