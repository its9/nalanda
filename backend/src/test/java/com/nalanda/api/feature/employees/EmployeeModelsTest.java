package com.nalanda.api.feature.employees;


/* Focused tests for the employees behavior and validation. */
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

class EmployeeModelsTest {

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
    void acceptsBelAndPersonalEmailsAndNumericContactFields() {
        EmployeeRequest request = new EmployeeRequest("00123", "Employee", "Quality SBU", "Quality Wing",
                "employee@bel.co.in", "personal@example.com", "0123456789", "1234", null, null, "ACTIVE");

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void allowsPersonalEmailToBeOmitted() {
        EmployeeRequest request = new EmployeeRequest("00123", "Employee", "Quality SBU", "Quality Wing",
                "employee@bel.co.in", null, "0123456789", "1234", null, null, "ACTIVE");

        assertTrue(validator.validate(request).isEmpty());
    }

    @Test
    void requiresSbu() {
        EmployeeRequest request = new EmployeeRequest("00123", "Employee", " ", "Quality Wing",
                "employee@bel.co.in", null, "0123456789", "1234", null, null, "ACTIVE");

        assertTrue(validator.validate(request).stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("sbuCode")));
    }

    @Test
    void rejectsNonBelEmailAndNonNumericEmployeeAndPhoneNumbers() {
        EmployeeRequest request = new EmployeeRequest("EMP123", "Employee", "Quality SBU", "Quality Wing",
                "employee@example.com", "not-an-email", "123ABC", "12-34", null, null, "ACTIVE");
        Set<String> invalidFields = validator.validate(request).stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());

        assertTrue(invalidFields.contains("employeeId"));
        assertTrue(invalidFields.contains("belEmail"));
        assertTrue(invalidFields.contains("personalEmail"));
        assertTrue(invalidFields.contains("phone"));
        assertTrue(invalidFields.contains("internalPhone"));
        assertFalse(invalidFields.isEmpty());
    }

    @Test
    void normalizesDesignationToUppercase() {
        EmployeeRequest request = new EmployeeRequest("123", "Employee", "Quality SBU", "Quality Wing",
                "employee@bel.co.in", null, "0123456789", "1234", "agm", null, "ACTIVE");

        assertEquals("AGM", request.designation());
    }

    @Test
    void normalizesSupportedGendersAndDefaultsToNotPreferred() {
        EmployeeRequest defaultGender = new EmployeeRequest("123", "Employee", "Quality SBU", "Quality Wing",
                "employee@bel.co.in", null, "0123456789", "1234", null, null, "ACTIVE");
        EmployeeRequest female = new EmployeeRequest("124", "Employee", "Quality SBU", "Quality Wing",
                "employee@bel.co.in", null, "0123456789", "1234", null, null, "ACTIVE", "female");
        EmployeeRequest invalidGender = new EmployeeRequest("125", "Employee", "Quality SBU", "Quality Wing",
                "employee@bel.co.in", null, "0123456789", "1234", null, null, "ACTIVE", "OTHER");

        assertEquals("NOT_PREFERRED", defaultGender.gender());
        assertEquals("FEMALE", female.gender());
        assertTrue(validator.validate(invalidGender).stream()
                .anyMatch(violation -> violation.getPropertyPath().toString().equals("gender")));
    }

    @Test
    void serializesBelEmailThroughLegacyEmailProperty() throws Exception {
        EmployeeResponse response = new EmployeeResponse("123", "Employee", "Quality SBU", "QUALITY", "Quality Wing",
                "employee@bel.co.in", "personal@example.com", "0123456789", "1234", null, null, "ACTIVE");

        String json = new ObjectMapper().writeValueAsString(response);

        assertTrue(json.contains("\"employeeId\":\"123\""));
        assertFalse(json.contains("\"id\""));
        assertTrue(json.contains("\"email\":\"employee@bel.co.in\""));
        assertTrue(json.contains("\"belEmail\":\"employee@bel.co.in\""));
        assertTrue(json.contains("\"personalEmail\":\"personal@example.com\""));
        assertTrue(json.contains("\"sbuCode\":\"QUALITY\""));
    }
}
