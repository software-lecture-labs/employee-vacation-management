package com.dogus.vacation.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

import com.dogus.vacation.AbstractIntegrationTest;
import com.dogus.vacation.domain.model.Department;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.enums.Role;
import com.dogus.vacation.infrastructure.persistence.DepartmentRepository;
import com.dogus.vacation.infrastructure.persistence.EmployeeRepository;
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
 * Bekleyen talebi geri çekmeyi uçtan uca doğrular (FR-18, BR-14).
 *
 * <p>Kurulum: yönetici ve ekibinden bir çalışan; çalışan gelecek yıl için bir hastalık izni
 * talebi açar (bakiye istemez).
 */
class WithdrawLeaveIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Sifre123!";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Clock clock;

    private MockMvc mockMvc;
    private String ownerToken;
    private String managerToken;
    private long leaveId;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        LocalDate monday = LocalDate.of(LocalDate.now(clock).getYear() + 1, 3, 1)
                .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));

        Department department = departmentRepository.save(TestData.department());
        Employee manager = saveWithPassword(TestData.employee(department, Role.MANAGER));
        Employee owner = TestData.employee(department, Role.EMPLOYEE);
        owner.setManager(manager);
        owner = saveWithPassword(owner);
        ownerToken = bearer(owner);
        managerToken = bearer(manager);

        String body = "{\"leaveTypeId\":" + leaveType("SICK").getId()
                + ",\"startDate\":\"" + monday + "\",\"endDate\":\"" + monday.plusDays(1) + "\"}";
        String json = mockMvc.perform(post("/api/leave-requests").header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        leaveId = ((Number) JsonPath.read(json, "$.leave.id")).longValue();
    }

    @Test
    void ownerWithdrawsPendingRequestAndHistoryGetsASecondRow() throws Exception {
        withdraw(leaveId, ownerToken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leave.id").value(leaveId))
                .andExpect(jsonPath("$.leave.status").value("WITHDRAWN"));

        assertThat(countRows("leave_request_history")).isEqualTo(2);
    }

    @Test
    void managerCannotWithdrawSomeoneElsesRequest() throws Exception {
        withdraw(leaveId, managerToken)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACTION_NOT_ALLOWED"));

        assertThat(countRows("leave_request_history")).isEqualTo(1);
    }

    @Test
    void withdrawnRequestCannotBeWithdrawnAgain() throws Exception {
        withdraw(leaveId, ownerToken).andExpect(status().isOk());

        withdraw(leaveId, ownerToken)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
        assertThat(countRows("leave_request_history")).isEqualTo(2);
    }

    @Test
    void unknownRequestIs404() throws Exception {
        withdraw(999_999L, ownerToken)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LEAVE_REQUEST_NOT_FOUND"));
    }

    @Test
    void withdrawRequiresToken() throws Exception {
        mockMvc.perform(post("/api/leave-requests/" + leaveId + "/withdraw"))
                .andExpect(status().isUnauthorized());
    }

    // ---- yardımcılar ----

    private org.springframework.test.web.servlet.ResultActions withdraw(long id, String token) throws Exception {
        return mockMvc.perform(post("/api/leave-requests/" + id + "/withdraw").header(HttpHeaders.AUTHORIZATION, token));
    }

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
