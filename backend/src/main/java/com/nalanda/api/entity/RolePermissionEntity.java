
package com.nalanda.api.entity;

import java.io.Serializable;
import java.util.Objects;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

@Entity
@Table(name = "role_permissions")
public class RolePermissionEntity {

    @EmbeddedId
    private Id id;

    @Embeddable
    public static class Id implements Serializable {

        private static final long serialVersionUID = 1L;

        @Column(name = "role_id", nullable = false)
        private Long roleId;

        @Column(name = "permission_code", nullable = false, length = 100)
        private String permissionCode;

        public Id() {
        }

        public Id(Long roleId, String permissionCode) {
            this.roleId = roleId;
            this.permissionCode = permissionCode;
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

            return Objects.equals(roleId, id.roleId)
                    && Objects.equals(permissionCode, id.permissionCode);
        }

        @Override
        public int hashCode() {
            return Objects.hash(roleId, permissionCode);
        }
    }

    public RolePermissionEntity() {
    }

    public RolePermissionEntity(Long roleId, String permissionCode) {
        this.id = new Id(roleId, permissionCode);
    }
}
