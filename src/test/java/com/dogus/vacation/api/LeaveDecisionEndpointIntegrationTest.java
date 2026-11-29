package com.dogus.vacation.api;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;

import com.dogus.vacation.AbstractIntegrationTest;
import com.dogus.vacation.domain.model.Department;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.domain.model.enums.Role;
import com.dogus.vacation.infrastructure.persistence.DepartmentRepository;
import com.dogus.vacation.infrastructure.persistence.EmployeeRepository;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import com.dogus.vacation.support.TestData;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Onay ve red uçlarını HTTP üzerinden doğrular: rol kontrolü, gövde ve hata biçimi. İş kuralları
 * ve rollback senaryoları {@code LeaveDecisionIntegrationTest}'tedir.
 */
class LeaveDecisionEndpointIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Sifre123!";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Clock clock;

    private MockMvc mockMvc;
    private Employee manager;
    private Employee member;
    private long leaveId;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        Department department = departmentRepository.save(TestData.department());
        manager = saveWithPassword(TestData.employee(department, Role.MANAGER));
        Employee newMember = TestData.employee(department, Role.EMPLOYEE);
        newMember.setManager(manager);
        member = saveWithPassword(newMember);
        LocalDate start = LocalDate.now(clock).plusDays(10);
        LeaveRequest leave = leaveRequestRepository.save(
                TestData.leaveRequest(member, leaveType("SICK"), start, start.plusDays(1), "2"));
        leaveId = leave.getId();
    }

    @Test
    void managerApprovesOverHttp() throws Exception {
        mockMvc.perform(post("/api/leave-requests/" + leaveId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leave.id").value(leaveId))
                .andExpect(jsonPath("$.leave.status").value("APPROVED"))
                .andExpect(jsonPath("$.leave.approver.id").value(manager.getId()));
    }

    @Test
    void managerRejectsOverHttpWithAReason() throws Exception {
        mockMvc.perform(post("/api/leave-requests/" + leaveId + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"Ekip o hafta yoğun\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leave.status").value("REJECTED"))
                .andExpect(jsonPath("$.leave.decisionNote").value("Ekip o hafta yoğun"));
    }

    @Test
    void rejectWithoutAReasonIs400() throws Exception {
        mockMvc.perform(post("/api/leave-requests/" + leaveId + "/reject")
                        .header(HttpHeaders.AUTHORIZATION, bearer(manager))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("reason"));
    }

    @Test
    void employeeRoleCannotApprove() throws Exception {
        mockMvc.perform(post("/api/leave-requests/" + leaveId + "/approve")
                        .header(HttpHeaders.AUTHORIZATION, bearer(member)))
                .andExpect(status().isForbidden());
    }

    @Test
    void approveRequiresToken() throws Exception {
        mockMvc.perform(post("/api/leave-requests/" + leaveId + "/approve"))
                .andExpect(status().isUnauthorized());
    }

    // ---- yardımcılar ----

    private Employee saveWithPassword(Employee newEmployee) {
        newEmployee.setPasswordHash(passwordEncoder.encode(PASSWORD));
        return employeeRepository.save(newEmployee);
    }

    private String bearer(Employee who) throws Exception {
        String body = "{\"email\":\"" + who.getEmail() + "\",\"password\":\"" + PASSWORD + "\"}";
        String json = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(json, "$.accessToken");
    }
}
