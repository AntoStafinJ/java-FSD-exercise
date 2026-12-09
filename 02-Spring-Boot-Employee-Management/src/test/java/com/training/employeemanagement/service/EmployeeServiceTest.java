package com.training.employeemanagement.service;

import com.training.employeemanagement.dto.EmployeeRequest;
import com.training.employeemanagement.dto.EmployeeResponse;
import com.training.employeemanagement.exception.DuplicateEmployeeException;
import com.training.employeemanagement.exception.ResourceNotFoundException;
import com.training.employeemanagement.model.Employee;
import com.training.employeemanagement.repository.EmployeeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmployeeServiceTest {

    @Mock
    private EmployeeRepository employeeRepository;

    private EmployeeService service;

    @BeforeEach
    void setUp() {
        service = new EmployeeService(employeeRepository);
    }

    private EmployeeRequest buildRequest(String firstName, String email, String mobile,
                                         String department, Double salary, LocalDate joiningDate) {
        EmployeeRequest r = new EmployeeRequest();
        r.setFirstName(firstName);
        r.setLastName("Kumar");
        r.setEmail(email);
        r.setMobileNumber(mobile);
        r.setDateOfBirth(LocalDate.now().minusYears(28));
        r.setGender("male");
        r.setDepartment(department);
        r.setDesignation("Software Developer");
        r.setSalary(salary);
        r.setJoiningDate(joiningDate);
        r.setEmploymentType("full_time");
        r.setExperience(3);
        r.setSkills(List.of("Java", "Spring Boot"));
        r.setPinCode("600119");
        r.setAddress("Sholinganallur, Chennai, Tamil Nadu");
        return r;
    }

    private Employee buildEntity(String id, String firstName, String email, String mobile,
                                 String department, Double salary, LocalDate joiningDate) {
        Employee e = new Employee(
                firstName, "Kumar", email, mobile,
                LocalDate.now().minusYears(28), "MALE", department, "Software Developer",
                salary, joiningDate, "FULL_TIME", 3,
                List.of("Java", "Spring Boot"), "600119", "Sholinganallur, Chennai, Tamil Nadu"
        );
        e.setEmployeeId(id);
        return e;
    }

    @Test
    void createAndCrudOperationsWork() {
        LocalDate joining = LocalDate.now().plusDays(5);
        when(employeeRepository.existsByEmailIgnoreCase("arun@gmail.com")).thenReturn(false);
        when(employeeRepository.existsByMobileNumber("9876543210")).thenReturn(false);
        when(employeeRepository.save(any(Employee.class))).thenAnswer(invocation -> {
            Employee saved = invocation.getArgument(0);
            if (saved.getEmployeeId() == null) {
                saved.setEmployeeId("emp-1");
            }
            return saved;
        });

        EmployeeResponse created = service.createEmployee(
                buildRequest("Arun", "ARUN@gmail.com", "9876543210", "it", 45000.0, joining));

        assertEquals("emp-1", created.employeeId());
        assertEquals("arun@gmail.com", created.email());
        assertEquals("IT", created.department());
        assertEquals("MALE", created.gender());
        assertEquals("FULL_TIME", created.employmentType());

        Employee stored = buildEntity("emp-1", "Arun", "arun@gmail.com", "9876543210", "IT", 45000.0, joining);
        when(employeeRepository.findAll()).thenReturn(List.of(stored));
        when(employeeRepository.findById("emp-1")).thenReturn(Optional.of(stored));
        when(employeeRepository.existsByEmailIgnoreCaseAndEmployeeIdNot("arun@gmail.com", "emp-1")).thenReturn(false);
        when(employeeRepository.existsByMobileNumberAndEmployeeIdNot("9876543210", "emp-1")).thenReturn(false);

        assertEquals(1, service.getAllEmployees().size());
        assertEquals("Arun", service.getEmployeeById("emp-1").firstName());

        EmployeeRequest updateReq = buildRequest("Arun Raj", "arun@gmail.com", "9876543210", "hr", 55000.0, LocalDate.now().plusDays(10));
        EmployeeResponse updated = service.updateEmployee("emp-1", updateReq);
        assertEquals("Arun Raj", updated.firstName());
        assertEquals("HR", updated.department());
        assertEquals(55000.0, updated.salary());

        service.deleteEmployee("emp-1");
        verify(employeeRepository).delete(stored);

        when(employeeRepository.findById("missing-id")).thenReturn(Optional.empty());
        assertThrows(ResourceNotFoundException.class, () -> service.getEmployeeById("missing-id"));
    }

    @Test
    void duplicateEmailOrMobileRejected() {
        when(employeeRepository.existsByEmailIgnoreCase("arun@gmail.com")).thenReturn(true);
        assertThrows(DuplicateEmployeeException.class, () ->
                service.createEmployee(buildRequest("Priya", "ARUN@GMAIL.COM", "9999999999", "HR", 50000.0, LocalDate.now().plusDays(1))));

        when(employeeRepository.existsByEmailIgnoreCase("priya@gmail.com")).thenReturn(false);
        when(employeeRepository.existsByMobileNumber("9876543210")).thenReturn(true);
        assertThrows(DuplicateEmployeeException.class, () ->
                service.createEmployee(buildRequest("Priya", "priya@gmail.com", "9876543210", "HR", 50000.0, LocalDate.now().plusDays(1))));
    }

    @Test
    void businessRulesRejectInvalidValues() {
        EmployeeRequest underAge = buildRequest("Young", "young@gmail.com", "9876543210", "IT", 30000.0, LocalDate.now().plusDays(1));
        underAge.setDateOfBirth(LocalDate.now().minusYears(17));
        underAge.setExperience(0);
        assertThrows(IllegalArgumentException.class, () -> service.createEmployee(underAge));

        EmployeeRequest badDept = buildRequest("Arun", "arun@gmail.com", "9876543210", "DESIGN", 30000.0, LocalDate.now().plusDays(1));
        assertThrows(IllegalArgumentException.class, () -> service.createEmployee(badDept));

        EmployeeRequest dupSkills = buildRequest("Arun", "arun@gmail.com", "9876543210", "IT", 30000.0, LocalDate.now().plusDays(1));
        dupSkills.setSkills(List.of("Java", "java"));
        assertThrows(IllegalArgumentException.class, () -> service.createEmployee(dupSkills));

        EmployeeRequest implausibleExp = buildRequest("Arun", "arun@gmail.com", "9876543210", "IT", 30000.0, LocalDate.now().plusDays(1));
        implausibleExp.setDateOfBirth(LocalDate.now().minusYears(20));
        implausibleExp.setExperience(5);
        assertThrows(IllegalArgumentException.class, () -> service.createEmployee(implausibleExp));
    }

    @Test
    void filtersSortingAndAnalyticsWork() {
        LocalDate d1 = LocalDate.now().plusDays(5);
        LocalDate d2 = LocalDate.now().plusDays(15);
        LocalDate d3 = LocalDate.now().plusDays(30);

        Employee e1 = buildEntity("emp-1", "Arun", "arun@gmail.com", "9876543210", "IT", 45000.0, d1);
        Employee e2 = buildEntity("emp-2", "Divya", "divya@gmail.com", "9876543211", "IT", 75000.0, d2);
        Employee e3 = buildEntity("emp-3", "Karthik", "karthik@gmail.com", "9876543212", "FINANCE", 60000.0, d3);

        when(employeeRepository.findByDepartment("IT")).thenReturn(List.of(e1, e2));
        when(employeeRepository.findByEmploymentType("FULL_TIME")).thenReturn(List.of(e1, e2, e3));
        when(employeeRepository.findByFirstNameContainingIgnoreCase("div")).thenReturn(List.of(e2));
        when(employeeRepository.findAllByOrderBySalaryDesc()).thenReturn(List.of(e2, e3, e1));
        when(employeeRepository.findBySalaryGreaterThan(50000.0)).thenReturn(List.of(e2, e3));
        when(employeeRepository.findTopByOrderBySalaryDesc()).thenReturn(Optional.of(e2));
        when(employeeRepository.findAll()).thenReturn(List.of(e1, e2, e3));
        when(employeeRepository.findByJoiningDateInclusive(d1, d2)).thenReturn(List.of(e1, e2));

        assertEquals(2, service.getByDepartment("IT").size());
        assertEquals(3, service.getByType("FULL_TIME").size());
        assertEquals(1, service.searchByFirstName("div").size());

        List<EmployeeResponse> sorted = service.getAllSortedBySalaryDesc();
        assertEquals("Divya", sorted.get(0).firstName());
        assertEquals("Arun", sorted.get(2).firstName());

        assertEquals(2, service.getBySalaryAbove(50000.0).size());
        assertEquals("Divya", service.getHighestPaidEmployee().firstName());

        Map<String, Double> avgByDept = service.getAverageSalaryByDepartment();
        assertEquals(60000.0, avgByDept.get("IT"));
        assertEquals(60000.0, avgByDept.get("FINANCE"));
        assertEquals(60000.0, service.getAverageSalaryForDepartment("IT"));

        assertEquals(2, service.getByJoiningDateBetween(d1, d2).size());
    }
}
