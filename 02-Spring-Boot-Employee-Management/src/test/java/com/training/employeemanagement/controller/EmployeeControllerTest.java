package com.training.employeemanagement.controller;

import com.training.employeemanagement.dto.EmployeeRequest;
import com.training.employeemanagement.dto.EmployeeResponse;
import com.training.employeemanagement.exception.DuplicateEmployeeException;
import com.training.employeemanagement.exception.ResourceNotFoundException;
import com.training.employeemanagement.service.EmployeeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(EmployeeController.class)
class EmployeeControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EmployeeService service;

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

    private EmployeeResponse buildResponse(String id, String firstName, String email, String mobile,
                                           String department, Double salary, LocalDate joiningDate) {
        return new EmployeeResponse(
                id, firstName, "Kumar", email, mobile,
                LocalDate.now().minusYears(28), "MALE", department, "Software Developer",
                salary, joiningDate, "FULL_TIME", 3,
                List.of("Java", "Spring Boot", "MongoDB"), "600119", "Sholinganallur, Chennai, Tamil Nadu"
        );
    }

    @Test
    void fullCrudAndQueryEndpointsWork() throws Exception {
        LocalDate j1 = LocalDate.now().plusDays(10);
        LocalDate j2 = LocalDate.now().plusDays(20);

        EmployeeResponse e1 = buildResponse("emp-1", "Arun", "arun@gmail.com", "9876543210", "IT", 45000.0, j1);
        EmployeeResponse e2 = buildResponse("emp-2", "Divya", "divya@gmail.com", "9876543211", "HR", 65000.0, j2);
        EmployeeResponse e1Updated = buildResponse("emp-1", "Arun Raj", "arun@gmail.com", "9876543210", "IT", 52000.0, j1);

        when(service.createEmployee(any(EmployeeRequest.class)))
                .thenReturn(e1)
                .thenReturn(e2);
        when(service.getAllEmployees()).thenReturn(List.of(e1, e2));
        when(service.getEmployeeById("emp-1")).thenReturn(e1);
        when(service.getByDepartment("IT")).thenReturn(List.of(e1));
        when(service.getByType("FULL_TIME")).thenReturn(List.of(e1, e2));
        when(service.searchByFirstName("div")).thenReturn(List.of(e2));
        when(service.getAllSortedBySalaryDesc()).thenReturn(List.of(e2, e1));
        when(service.getBySalaryAbove(50000.0)).thenReturn(List.of(e2));
        when(service.getHighestPaidEmployee()).thenReturn(e2);
        when(service.getAverageSalaryByDepartment()).thenReturn(Map.of("IT", 45000.0, "HR", 65000.0));
        when(service.getByJoiningDateBetween(j1, j1)).thenReturn(List.of(e1));
        when(service.updateEmployee(eq("emp-1"), any(EmployeeRequest.class))).thenReturn(e1Updated);
        doNothing().when(service).deleteEmployee("emp-1");
        when(service.getEmployeeById("missing")).thenThrow(new ResourceNotFoundException("Employee not found with ID: missing"));

        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(employeeJson("Arun", "arun@gmail.com", "9876543210", "IT", 45000.0, j1)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeId").value("emp-1"))
                .andExpect(jsonPath("$.firstName").value("Arun"));

        mockMvc.perform(post("/api/employees")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(employeeJson("Divya", "divya@gmail.com", "9876543211", "HR", 65000.0, j2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.employeeId").value("emp-2"));

        mockMvc.perform(get("/api/employees"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));

        mockMvc.perform(get("/api/employees/emp-1"))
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

        mockMvc.perform(put("/api/employees/emp-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(employeeJson("Arun Raj", "arun@gmail.com", "9876543210", "IT", 52000.0, j1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.firstName").value("Arun Raj"));

        mockMvc.perform(delete("/api/employees/emp-1"))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/employees/missing"))
                .andExpect(status().isNotFound());
    }

    @Test
    void duplicateAndValidationErrorsHandledCorrectly() throws Exception {
        LocalDate j1 = LocalDate.now().plusDays(10);
        String valid = employeeJson("Arun", "arun@gmail.com", "9876543210", "IT", 45000.0, j1);
        EmployeeResponse created = buildResponse("emp-1", "Arun", "arun@gmail.com", "9876543210", "IT", 45000.0, j1);

        when(service.createEmployee(any(EmployeeRequest.class)))
                .thenReturn(created)
                .thenThrow(new DuplicateEmployeeException("Email is already registered"));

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
