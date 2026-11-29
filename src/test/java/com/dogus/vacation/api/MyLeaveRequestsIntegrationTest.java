package com.dogus.vacation.api;

import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
 * Kendi taleplerini listeleme ve talep detayını uçtan uca doğrular (FR-19).
 *
 * <p>Kurulum: yönetici Mehmet ve ekibinden Ayşe; aynı departmanda başka bir çalışan Can; bir İK.
 * Ayşe iki, Can bir hastalık izni talebi açar (hastalık izni bakiye istemez). Tarihler gelecek
 * yılın Mart ayındadır.
 */
class MyLeaveRequestsIntegrationTest extends AbstractIntegrationTest {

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
    private Employee ayse;
    private String ayseToken;
    private String managerToken;
    private String canToken;
    private String hrToken;
    private LocalDate monday;
    private long ayseFirstId;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        int year = LocalDate.now(clock).getYear() + 1;
        monday = LocalDate.of(year, 3, 1).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));

        Department department = departmentRepository.save(TestData.department());
        Employee manager = saveWithPassword(TestData.employee(department, Role.MANAGER));
        Employee newAyse = TestData.employee(department, Role.EMPLOYEE);
        newAyse.setManager(manager);
        ayse = saveWithPassword(newAyse);
        Employee can = saveWithPassword(TestData.employee(department, Role.EMPLOYEE));
        Employee hr = saveWithPassword(TestData.employee(department, Role.HR));

        ayseToken = bearer(ayse);
        managerToken = bearer(manager);
        canToken = bearer(can);
        hrToken = bearer(hr);

        ayseFirstId = submitSick(ayseToken, monday, monday.plusDays(1));
        submitSick(ayseToken, monday.plusWeeks(2), monday.plusWeeks(2));
        submitSick(canToken, monday, monday);
    }

    // ---- GET /api/leave-requests/mine ----

    @Test
    void mineListsOnlyTheCallersRequestsNewestFirst() throws Exception {
        mockMvc.perform(get("/api/leave-requests/mine").header(HttpHeaders.AUTHORIZATION, ayseToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leaves.totalElements").value(2))
                .andExpect(jsonPath("$.leaves.size").value(20))
                .andExpect(jsonPath("$.leaves.content[0].startDate").value(monday.plusWeeks(2).toString()))
                .andExpect(jsonPath("$.leaves.content[1].startDate").value(monday.toString()))
                .andExpect(jsonPath("$.leaves.content[0].employee.id").value(ayse.getId()))
                .andExpect(jsonPath("$.leaves.content[0].leaveType.code").value("SICK"))
                .andExpect(jsonPath("$.leaves.content[0].status").value("PENDING"));
    }

    @Test
    void mineCanBePagedAndFilteredByStatus() throws Exception {
        mockMvc.perform(get("/api/leave-requests/mine").param("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, ayseToken))
                .andExpect(jsonPath("$.leaves.content.length()").value(1))
                .andExpect(jsonPath("$.leaves.totalPages").value(2));

        mockMvc.perform(get("/api/leave-requests/mine").param("status", "APPROVED")
                        .header(HttpHeaders.AUTHORIZATION, ayseToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leaves.totalElements").value(0));
    }

    @Test
    void mineRejectsInvalidPageSizeAndStatus() throws Exception {
        mockMvc.perform(get("/api/leave-requests/mine").param("size", "0")
                        .header(HttpHeaders.AUTHORIZATION, ayseToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        mockMvc.perform(get("/api/leave-requests/mine").param("status", "BILINMIYOR")
                        .header(HttpHeaders.AUTHORIZATION, ayseToken))
                .andExpect(status().isBadRequest());
    }

    @Test
    void mineRequiresToken() throws Exception {
        mockMvc.perform(get("/api/leave-requests/mine")).andExpect(status().isUnauthorized());
    }

    // ---- GET /api/leave-requests/{id} ----

    @Test
    void ownerSeesDetailAndHistory() throws Exception {
        mockMvc.perform(get("/api/leave-requests/" + ayseFirstId).header(HttpHeaders.AUTHORIZATION, ayseToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.leave.id").value(ayseFirstId))
                .andExpect(jsonPath("$.leave.workingDays").value(2))
                .andExpect(jsonPath("$.leave.status").value("PENDING"))
                .andExpect(jsonPath("$.history.length()").value(1))
                .andExpect(jsonPath("$.history[0].toStatus").value("PENDING"))
                .andExpect(jsonPath("$.history[0].fromStatus").isEmpty())
                .andExpect(jsonPath("$.history[0].actor.id").value(ayse.getId()));
    }

    @Test
    void managerAndHrCanSeeTheDetail() throws Exception {
        mockMvc.perform(get("/api/leave-requests/" + ayseFirstId).header(HttpHeaders.AUTHORIZATION, managerToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/leave-requests/" + ayseFirstId).header(HttpHeaders.AUTHORIZATION, hrToken))
                .andExpect(status().isOk());
    }

    @Test
    void otherEmployeeCannotSeeTheDetail() throws Exception {
        mockMvc.perform(get("/api/leave-requests/" + ayseFirstId).header(HttpHeaders.AUTHORIZATION, canToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACTION_NOT_ALLOWED"));
    }

    @Test
    void unknownRequestIs404() throws Exception {
        mockMvc.perform(get("/api/leave-requests/999999").header(HttpHeaders.AUTHORIZATION, ayseToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LEAVE_REQUEST_NOT_FOUND"));
    }

    // ---- yardımcılar ----

    private long submitSick(String token, LocalDate start, LocalDate end) throws Exception {
        String body = "{\"leaveTypeId\":" + leaveType("SICK").getId()
                + ",\"startDate\":\"" + start + "\",\"endDate\":\"" + end + "\"}";
        String json = mockMvc.perform(post("/api/leave-requests").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(json, "$.leave.id")).longValue();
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
