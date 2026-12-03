package com.nalanda.api.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;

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
            TrainingTestEntity.class,
            UnitEntity.class,
            UserEntity.class,
            UserRoleEntity.class);

    @Test
    void everySchemaTableHasASeparateEntityMapping() throws Exception {
        Path schemaDirectory = Path.of(getClass().getClassLoader().getResource("db/01_units.sql").toURI())
                .getParent();
        Pattern createTable = Pattern.compile("CREATE\\s+TABLE\\s+(?:IF\\s+NOT\\s+EXISTS\\s+)?([a-z_]+)",
                Pattern.CASE_INSENSITIVE);
        Set<String> schemaTables;
        try (var files = Files.list(schemaDirectory)) {
            schemaTables = files.filter(path -> path.toString().endsWith(".sql"))
                    .map(path -> {
                        try {
                            return Files.readString(path);
                        } catch (java.io.IOException exception) {
                            throw new java.io.UncheckedIOException(exception);
                        }
                    })
                    .flatMap(sql -> {
                        var matcher = createTable.matcher(sql);
                        return matcher.find() ? java.util.stream.Stream.of(matcher.group(1).toLowerCase())
                                : java.util.stream.Stream.empty();
                    })
                    .collect(Collectors.toSet());
        }
        Set<String> entityTables = ENTITY_TYPES.stream()
                .map(type -> type.getAnnotation(Table.class).name())
                .collect(Collectors.toSet());

        assertEquals(schemaTables, entityTables);
        assertEquals(ENTITY_TYPES.size(), entityTables.size());
    }

    @Test
    void unitAndSbuForeignKeysMatchTheDatabaseSchema() throws Exception {
        assertJoinColumn(SbuEntity.class, "unit", "unit_id", "fk_sbu_unit");
        assertJoinColumn(EmployeeEntity.class, "sbu", "sbu_id", "fk_employee_sbu");

        assertEquals(FetchType.LAZY, SbuEntity.class.getDeclaredField("unit")
                .getAnnotation(ManyToOne.class).fetch());
        assertEquals("unit", UnitEntity.class.getDeclaredField("sbus")
                .getAnnotation(OneToMany.class).mappedBy());
        assertEquals("sbu", SbuEntity.class.getDeclaredField("employees")
                .getAnnotation(OneToMany.class).mappedBy());
    }

    @Test
    void belEmailHasADatabaseUniqueConstraint() {
        var constraints = EmployeeEntity.class.getAnnotation(Table.class).uniqueConstraints();

        assertEquals(1, constraints.length);
        assertEquals("uq_employees_bel_email", constraints[0].name());
        assertEquals("bel_email", constraints[0].columnNames()[0]);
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
}
