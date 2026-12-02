package com.nalanda.api.feature.departments;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

class DepartmentModelsTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        validatorFactory.close();
    }

    @Test
    void allowsAdminToCreateDepartmentWithoutManuallySupplyingCode() {
        DepartmentRequest request = new DepartmentRequest(null, "Quality", "BLR", null);

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void requiresUnitForDepartmentCreation() {
        DepartmentRequest request = new DepartmentRequest(null, "Quality", " ", null);

        Set<String> invalidFields = validator.validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());

        assertTrue(invalidFields.contains("unitCode"));
    }

    @Test
    void generatesUppercaseDepartmentCodesWithCollisionSuffixesWithinLimit() {
        assertEquals("QUALITYASSURANCE", DepartmentsService.generatedDepartmentCode("Quality & Assurance", 1));
        assertEquals("QUALITY-2", DepartmentsService.generatedDepartmentCode("Quality", 2));
        assertTrue(DepartmentsService.generatedDepartmentCode("A very long department name with a collision", 123)
                .length() <= 20);
    }
}
