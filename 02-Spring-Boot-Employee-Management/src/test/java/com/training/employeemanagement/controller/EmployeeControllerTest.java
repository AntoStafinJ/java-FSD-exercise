package com.training.employeemanagement.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class EmployeeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    private String employeeJson(String firstName, String email, String mobile,
                                String department, double salary, LocalDate joiningDate) {
        return """
                {
                  "firstName": "%s",
                  "lastName": "Kumar",
                  "email": "%s",
                  "mobileNumber": "%s",
                  "dateOfBirth": "%s",
                  "gender": "MALE",
                  "department": "%s",
                  "designation": "Software Developer",
                  "salary": %.2f,
                  "joiningDate": "%s",
                  "employmentType": "FULL_TIME",
                  "experience": 3,
                  "skills": ["Java", "Spring Boot", "MongoDB"],
                  "pinCode": "600119",
                  "address": "Sholinganallur, Chennai, Tamil Nadu"
                }
                """.formatted(
                firstName,
                email,
                mobile,
                LocalDate.now().minusYears(28),
                department,
                salary,
                joiningDate
        );
    }

    @Test
    void fullCrudAndQueryEndpointsWork() throws Exception {
        LocalDate j1 = LocalDate.now().plusDays(10);
        LocalDate j2 = LocalDate.now().plusDays(20);

        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(employeeJson("Arun", "arun@gmail.com", "9876543210", "IT", 45000.0, j1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeId").value(1))
                .andExpect(jsonPath("$.firstName").value("Arun"));

        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(employeeJson("Divya", "divya@gmail.com", "9876543211", "HR", 65000.0, j2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeId").value(2));

        mockMvc.perform(get("/api/employees"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(get("/api/employees/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("arun@gmail.com"));

        mockMvc.perform(get("/api/employees/department/IT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/api/employees/type/FULL_TIME"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(get("/api/employees/search").param("firstName", "div"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].firstName").value("Divya"));

        mockMvc.perform(get("/api/employees/sorted/salary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].firstName").value("Divya"));

        mockMvc.perform(get("/api/employees/salary/above/50000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(get("/api/employees/highest-paid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Divya"));

        mockMvc.perform(get("/api/employees/average-salary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.IT").value(45000.0))
                .andExpect(jsonPath("$.HR").value(65000.0));

        mockMvc.perform(get("/api/employees/joined-between")
                        .param("startDate", j1.toString())
                        .param("endDate", j1.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)));

        mockMvc.perform(put("/api/employees/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(employeeJson("Arun Raj", "arun@gmail.com", "9876543210", "IT", 52000.0, j1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Arun Raj"));

        mockMvc.perform(delete("/api/employees/1"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/employees/1"))
                .andExpect(status().isNotFound());
    }

    @Test
    void duplicateAndValidationErrorsHandledCorrectly() throws Exception {
        LocalDate j1 = LocalDate.now().plusDays(10);
        String valid = employeeJson("Arun", "arun@gmail.com", "9876543210", "IT", 45000.0, j1);

        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(valid))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(valid))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));

        String invalid = """
                {
                  "firstName": "A",
                  "lastName": "",
                  "email": "bad-email",
                  "mobileNumber": "123",
                  "dateOfBirth": "%s",
                  "gender": "MALE",
                  "department": "IT",
                  "designation": "SD",
                  "salary": 5000.0,
                  "joiningDate": "%s",
                  "employmentType": "FULL_TIME",
                  "experience": 45,
                  "skills": [],
                  "pinCode": "12",
                  "address": "Short"
                }
                """.formatted(LocalDate.now().plusDays(1), LocalDate.now().minusDays(1));

        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.error").value("Validation Failed"));
    }
}
