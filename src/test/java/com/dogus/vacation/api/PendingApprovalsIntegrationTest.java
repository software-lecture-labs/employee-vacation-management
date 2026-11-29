package com.dogus.vacation.api;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.TemporalAdjusters;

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
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Onay bekleyenler listesini uçtan uca doğrular (FR-20, FR-30, BR-07, BR-18).
 *
 * <p>Kurulum: iki yönetici ve ekipleri, yöneticisi olmayan bir çalışan, iki İK. Talepler
 * hastalık izni olarak açılır (bakiye istemez).
 */
class PendingApprovalsIntegrationTest extends AbstractIntegrationTest {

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
    private LocalDate monday;

    private Employee managerA;
    private Employee teamMemberA;
    private Employee teamMemberB;
    private Employee withoutManager;
    private Employee hr1;
    private Employee hr2;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        monday = LocalDate.of(LocalDate.now(clock).getYear() + 1, 3, 1)
                .with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));

        Department department = departmentRepository.save(TestData.department());
        managerA = saveWithPassword(TestData.employee(department, Role.MANAGER));
        Employee managerB = saveWithPassword(TestData.employee(department, Role.MANAGER));
        teamMemberA = saveWithPassword(withManager(TestData.employee(department, Role.EMPLOYEE), managerA));
        teamMemberB = saveWithPassword(withManager(TestData.employee(department, Role.EMPLOYEE), managerB));
        withoutManager = saveWithPassword(TestData.employee(department, Role.EMPLOYEE));
        hr1 = saveWithPassword(TestData.employee(department, Role.HR));
        hr2 = saveWithPassword(TestData.employee(department, Role.HR));
    }

    @Test
    void managerSeesOnlyOwnTeamsPendingRequests() throws Exception {
        long mine = submit(teamMemberA);
        submit(teamMemberB);
        submit(withoutManager);

        pending(bearer(managerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.totalElements").value(1))
                .andExpect(jsonPath("$.items.content[0].kind").value("LEAVE_REQUEST"))
                .andExpect(jsonPath("$.items.content[0].leave.id").value(mine))
                .andExpect(jsonPath("$.items.content[0].leave.employee.id").value(teamMemberA.getId()))
                .andExpect(jsonPath("$.items.content[0].urgent").value(false));
    }

    @Test
    void hrSeesEmployeesWithoutManagerAndOtherHrButNotOwnRequest() throws Exception {
        submit(teamMemberA);
        long orphan = submit(withoutManager);
        long otherHr = submit(hr2);
        submit(hr1);

        pending(bearer(hr1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.totalElements").value(2))
                .andExpect(jsonPath("$.items.content[?(@.leave.id == " + orphan + ")]").exists())
                .andExpect(jsonPath("$.items.content[?(@.leave.id == " + otherHr + ")]").exists());
    }

    @Test
    void requestOfInactiveManagersTeamGoesToHr() throws Exception {
        long request = submit(teamMemberA);
        managerA.setActive(false);
        employeeRepository.save(managerA);

        pending(bearer(hr1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.totalElements").value(1))
                .andExpect(jsonPath("$.items.content[0].leave.id").value(request));
    }

    @Test
    void withdrawnRequestLeavesTheList() throws Exception {
        String memberToken = bearer(teamMemberA);
        long request = submit(teamMemberA, memberToken);
        mockMvc.perform(post("/api/leave-requests/" + request + "/withdraw")
                        .header(HttpHeaders.AUTHORIZATION, memberToken))
                .andExpect(status().isOk());

        pending(bearer(managerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.totalElements").value(0));
    }

    @Test
    void cancellationRequestsAreListedAndCloseOnesAreUrgent() throws Exception {
        LocalDate today = LocalDate.now(clock);
        LeaveRequest soon = saveCancellationRequest(teamMemberA, today.plusDays(2));
        LeaveRequest later = saveCancellationRequest(teamMemberA, today.plusDays(10));

        pending(bearer(managerA))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.totalElements").value(2))
                .andExpect(jsonPath("$.items.content[0].leave.id").value(soon.getId()))
                .andExpect(jsonPath("$.items.content[0].kind").value("CANCELLATION_REQUEST"))
                .andExpect(jsonPath("$.items.content[0].leave.status").value("CANCEL_REQUESTED"))
                .andExpect(jsonPath("$.items.content[0].cancelRequestReason").value("Plan değişti"))
                .andExpect(jsonPath("$.items.content[0].urgent").value(true))
                .andExpect(jsonPath("$.items.content[1].leave.id").value(later.getId()))
                .andExpect(jsonPath("$.items.content[1].urgent").value(false));
    }

    @Test
    void employeeRoleGets403() throws Exception {
        pending(bearer(teamMemberA))
                .andExpect(status().isForbidden());
    }

    @Test
    void sizeAbove100IsRejected() throws Exception {
        mockMvc.perform(get("/api/leave-requests/pending").param("size", "101")
                        .header(HttpHeaders.AUTHORIZATION, bearer(managerA)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void pendingRequiresToken() throws Exception {
        mockMvc.perform(get("/api/leave-requests/pending"))
                .andExpect(status().isUnauthorized());
    }

    // ---- yardımcılar ----

    private ResultActions pending(String token) throws Exception {
        return mockMvc.perform(get("/api/leave-requests/pending").header(HttpHeaders.AUTHORIZATION, token));
    }

    private long submit(Employee who) throws Exception {
        return submit(who, bearer(who));
    }

    private long submit(Employee who, String token) throws Exception {
        String body = "{\"leaveTypeId\":" + leaveType("SICK").getId()
                + ",\"startDate\":\"" + monday + "\",\"endDate\":\"" + monday.plusDays(1) + "\"}";
        String json = mockMvc.perform(post("/api/leave-requests").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.leave.id")).longValue();
    }

    /** Onaylanmış ve iptal talebi açılmış izni doğrudan kaydeder; onay ucu henüz ayrı bir iş. */
    private LeaveRequest saveCancellationRequest(Employee owner, LocalDate start) {
        LocalDate today = LocalDate.now(clock);
        OffsetDateTime now = OffsetDateTime.now(clock);
        LeaveRequest leave = new LeaveRequest(owner, leaveType("SICK"), start, start, BigDecimal.ONE, null);
        leave.approve(managerA, today, now);
        leave.requestCancellation("Plan değişti", today, now);
        return leaveRequestRepository.save(leave);
    }

    private static Employee withManager(Employee employee, Employee manager) {
        employee.setManager(manager);
        return employee;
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
