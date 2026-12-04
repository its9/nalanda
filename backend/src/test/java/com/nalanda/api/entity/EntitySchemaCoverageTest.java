package com.nalanda.api.entity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import jakarta.persistence.Column;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

import org.hibernate.annotations.ColumnDefault;
import org.junit.jupiter.api.Test;

class EntitySchemaCoverageTest {

    private static final Set<Class<?>> ENTITY_TYPES = Set.of(
            ApplicationSettingEntity.class,
            AttendanceEntity.class,
            BackupHistoryEntity.class,
            DocumentEntity.class,
            EmployeeEntity.class,
            FacultyEntity.class,
            FeedbackEntity.class,
            HallEntity.class,
            NominationEntity.class,
            ProgramEligibleDesignationEntity.class,
            ProgramEntity.class,
            ProgramFacultyEntity.class,
            ProgramFolderEntity.class,
            ProgramHallEntity.class,
            ProgramSettingEntity.class,
            ProgramTypeEntity.class,
            ReportEntity.class,
            RoleEntity.class,
            RolePermissionEntity.class,
            SbuEntity.class,
            TestResultEntity.class,
            TrainingMasterEntity.class,
            TrainingTestEntity.class,
            UnitEntity.class,
            UserEntity.class,
            UserRoleEntity.class);

    @Test
    void everyEntityMapsAUniqueTable() {
        Set<String> entityTables = ENTITY_TYPES.stream()
                .map(type -> type.getAnnotation(Table.class).name())
                .collect(java.util.stream.Collectors.toSet());

        assertEquals(ENTITY_TYPES.size(), entityTables.size());
        assertTrue(entityTables.contains("training_master"));
    }

    @Test
    void unitAndSbuForeignKeysMatchTheDatabaseSchema() throws Exception {
        assertJoinColumn(SbuEntity.class, "unit", "unit_id", "fk_sbu_unit");
        assertJoinColumn(EmployeeEntity.class, "sbu", "sbu_id", "fk_employee_sbu");
        assertJoinColumn(ProgramEntity.class, "programType", "program_type_id", "fk_program_type");
        assertJoinColumn(ProgramEntity.class, "createdBy", "created_by", "fk_program_created_by");
        assertJoinColumn(ProgramEntity.class, "training", "training_id", "fk_program_training");
        assertJoinColumn(NominationEntity.class, "program", "program_id", "fk_nominations_program");
        assertJoinColumn(NominationEntity.class, "employee", "employee_id", "fk_nominations_employee");
        assertJoinColumn(AttendanceEntity.class, "program", "program_id", "fk_attendance_program");
        assertJoinColumn(AttendanceEntity.class, "employee", "employee_id", "fk_attendance_employee");

        assertEquals(FetchType.LAZY, SbuEntity.class.getDeclaredField("unit")
                .getAnnotation(ManyToOne.class).fetch());
        assertEquals("unit", UnitEntity.class.getDeclaredField("sbus")
                .getAnnotation(OneToMany.class).mappedBy());
        assertEquals("sbu", SbuEntity.class.getDeclaredField("employees")
                .getAnnotation(OneToMany.class).mappedBy());
        assertEquals(EmployeeEntity.class,
                NominationEntity.class.getDeclaredField("employee").getType());
        assertEquals(EmployeeEntity.class,
                AttendanceEntity.class.getDeclaredField("employee").getType());
    }

    @Test
    void belEmailHasADatabaseUniqueConstraint() {
        var constraints = EmployeeEntity.class.getAnnotation(Table.class).uniqueConstraints();

        assertEquals(1, constraints.length);
        assertEquals("uq_employees_bel_email", constraints[0].name());
        assertEquals("bel_email", constraints[0].columnNames()[0]);
    }

    @Test
    void entityColumnsDeclareDatabaseTypesAndLengths() throws Exception {
        assertColumn(EmployeeEntity.class, "employeeNumber", "employee_number", "BIGINT UNSIGNED", 0);
        assertColumn(EmployeeEntity.class, "employeeName", "employee_name", "", 100);
        assertColumn(EmployeeEntity.class, "designation", "designation", "", 100);
        assertColumn(EmployeeEntity.class, "phone", "phone", "", 20);
        assertColumn(EmployeeEntity.class, "internalPhoneNumber", "internal_phone_number", "", 20);
        assertColumn(EmployeeEntity.class, "status", "status", "", 20);
        assertColumn(EmployeeEntity.class, "belEmail", "bel_email", "", 100);
        assertColumn(EmployeeEntity.class, "personalEmail", "personal_email", "", 100);

        Column totalHours = ProgramEntity.class.getDeclaredField("totalHours").getAnnotation(Column.class);
        assertEquals(8, totalHours.precision());
        assertEquals(2, totalHours.scale());

        Column hours = AttendanceEntity.class.getDeclaredField("hours").getAnnotation(Column.class);
        assertEquals(5, hours.precision());
        assertEquals(2, hours.scale());

        Column trainingId = TrainingMasterEntity.class.getDeclaredField("trainingId").getAnnotation(Column.class);
        assertEquals("training_id", trainingId.name());
        assertEquals("", trainingId.columnDefinition());
        assertEquals(GenerationType.IDENTITY, TrainingMasterEntity.class.getDeclaredField("trainingId")
                .getAnnotation(GeneratedValue.class).strategy());

        assertEquals("'ACTIVE'", EmployeeEntity.class.getDeclaredField("status")
                .getAnnotation(ColumnDefault.class).value());
        assertEquals("CURRENT_TIMESTAMP", EmployeeEntity.class.getDeclaredField("createdAt")
                .getAnnotation(ColumnDefault.class).value());

        assertArrayEquals(new String[] {"program_id", "employee_id"},
                NominationEntity.class.getAnnotation(Table.class).uniqueConstraints()[0].columnNames());
        assertArrayEquals(new String[] {"program_id", "employee_id", "attendance_date"},
                AttendanceEntity.class.getAnnotation(Table.class).uniqueConstraints()[0].columnNames());
    }

    private void assertJoinColumn(Class<?> entityType, String fieldName, String columnName, String foreignKeyName)
            throws Exception {
        var field = entityType.getDeclaredField(fieldName);
        assertNotNull(field.getAnnotation(ManyToOne.class));
        JoinColumn joinColumn = field.getAnnotation(JoinColumn.class);
        assertNotNull(joinColumn);
        assertEquals(columnName, joinColumn.name());
        assertEquals(foreignKeyName, joinColumn.foreignKey().name());
    }

    private void assertColumn(Class<?> entityType, String fieldName, String columnName, String columnDefinition,
            int length) throws Exception {
        var field = entityType.getDeclaredField(fieldName);
        Column column = field.getAnnotation(Column.class);
        JoinColumn joinColumn = field.getAnnotation(JoinColumn.class);
        if (column != null) {
            assertEquals(columnName, column.name());
            assertEquals(columnDefinition, column.columnDefinition());
            if (length > 0) {
                assertEquals(length, column.length());
            }
        } else {
            assertNotNull(joinColumn);
            assertEquals(columnName, joinColumn.name());
            assertEquals(columnDefinition, joinColumn.columnDefinition());
        }
    }
}
