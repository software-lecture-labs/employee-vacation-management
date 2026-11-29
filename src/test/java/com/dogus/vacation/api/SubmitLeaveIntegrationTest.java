package com.dogus.vacation.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

import com.dogus.vacation.AbstractIntegrationTest;
import com.dogus.vacation.domain.model.Department;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.domain.model.LeaveType;
import com.dogus.vacation.domain.model.enums.Role;
import com.dogus.vacation.infrastructure.persistence.DepartmentRepository;
import com.dogus.vacation.infrastructure.persistence.EmployeeRepository;
import com.dogus.vacation.infrastructure.persistence.LeaveBalanceRepository;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import com.dogus.vacation.infrastructure.persistence.LeaveTypeRepository;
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
 * İzin talebi açmayı uçtan uca doğrular (FR-14, FR-16, FR-17, BR-04, BR-06): gerçek giriş ve
 * JWT, güvenlik filtreleri, mediator, Validator, Handler ve PostgreSQL birlikte çalışır.
 *
 * <p>Kurulum: bir çalışan; gelecek yıl için 14 günlük yıllık ve 5 günlük mazeret bakiyesi.
 * Tarihler gelecek yılın Mart ayından seçilir; böylece test hangi gün koşarsa koşsun geçmiş
 * tarih veya yıl aşımı olmaz.
 */
class SubmitLeaveIntegrationTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "Sifre123!";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private LeaveTypeRepository leaveTypeRepository;

    @Autowired
    private LeaveBalanceRepository balanceRepository;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private Clock clock;

    private MockMvc mockMvc;
    private Employee employee;
    private String token;
    private int year;
    private LocalDate monday;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        year = LocalDate.now(clock).getYear() + 1;
        monday = LocalDate.of(year, 3, 1).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));

        Department department = departmentRepository.save(TestData.department());
        Employee newEmployee = TestData.employee(department, Role.EMPLOYEE);
        newEmployee.setPasswordHash(passwordEncoder.encode(PASSWORD));
        employee = employeeRepository.save(newEmployee);
        balanceRepository.save(TestData.balance(employee, leaveType("ANNUAL"), year, "14"));
        balanceRepository.save(TestData.balance(employee, leaveType("EXCUSE"), year, "5"));
        token = bearer(employee);
    }

    @Test
    void submitReturns201WithPendingRequestAndWritesFirstHistoryRow() throws Exception {
        String json = submit("ANNUAL", monday, monday.plusDays(2), "Aile ziyareti")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.leave.status").value("PENDING"))
                .andExpect(jsonPath("$.leave.workingDays").value(3))
                .andExpect(jsonPath("$.leave.employee.id").value(employee.getId()))
                .andExpect(jsonPath("$.leave.leaveType.code").value("ANNUAL"))
                .andExpect(jsonPath("$.leave.reason").value("Aile ziyareti"))
                .andExpect(jsonPath("$.leave.approver").isEmpty())
                .andReturn().getResponse().getContentAsString();

        Number id = JsonPath.read(json, "$.leave.id");
        assertThat(countRows("leave_requests")).isEqualTo(1);
        assertThat(countRows("leave_request_history")).isEqualTo(1);
        assertThat(countRows("balance_transactions")).as("bakiye talepte değil, onayda düşer").isZero();
        assertThat(leaveRequestRepository.findById(id.longValue())).isPresent();
    }

    @Test
    void locationHeaderPointsToTheNewRequest() throws Exception {
        var response = submit("ANNUAL", monday, monday, null)
                .andExpect(status().isCreated())
                .andReturn().getResponse();
        Number id = JsonPath.read(response.getContentAsString(), "$.leave.id");

        assertThat(response.getHeader("Location")).isEqualTo("/api/leave-requests/" + id);
    }

    @Test
    void weekendOnlyRangeIsRejectedWith400() throws Exception {
        LocalDate saturday = monday.plusDays(5);

        submit("ANNUAL", saturday, saturday.plusDays(1), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.fieldErrors[0].field").value("endDate"));
        assertThat(countRows("leave_requests")).isZero();
    }

    @Test
    void moreThan30WorkingDaysIsRejectedWith400() throws Exception {
        submit("SICK", monday, monday.plusWeeks(7), null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].message").value(org.hamcrest.Matchers.containsString("30 iş günü")));
    }

    @Test
    void pastStartDateIsRejectedByTheValidator() throws Exception {
        LocalDate yesterday = LocalDate.now(clock).minusDays(1);

        submit("SICK", yesterday, yesterday, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("startDate"));
    }

    @Test
    void overlappingRequestIsRejectedWith409() throws Exception {
        submit("ANNUAL", monday, monday.plusDays(2), null).andExpect(status().isCreated());

        submit("SICK", monday.plusDays(2), monday.plusDays(4), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OVERLAPPING_LEAVE_REQUEST"));
        assertThat(countRows("leave_requests")).isEqualTo(1);
    }

    @Test
    void withdrawnRequestDoesNotBlockTheSameDates() throws Exception {
        LeaveRequest old = new LeaveRequest(employee, leaveType("ANNUAL"), monday, monday.plusDays(2),
                new BigDecimal("3"), null);
        old.withdraw();
        leaveRequestRepository.save(old);

        submit("ANNUAL", monday, monday.plusDays(2), null).andExpect(status().isCreated());
    }

    @Test
    void insufficientBalanceIsRejectedWith422() throws Exception {
        submit("ANNUAL", monday, monday.plusWeeks(3).minusDays(3), null)
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_BALANCE"));
        assertThat(countRows("leave_requests")).isZero();
        assertThat(countRows("leave_request_history")).isZero();
    }

    @Test
    void excuseLeaveCannotExceedFiveDaysInAYearCountingPendingRequests() throws Exception {
        submit("EXCUSE", monday, monday.plusDays(2), null).andExpect(status().isCreated());

        submit("EXCUSE", monday.plusWeeks(1), monday.plusWeeks(1).plusDays(2), null)
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("EXCUSE_LEAVE_LIMIT_EXCEEDED"));
    }

    @Test
    void sickLeaveNeedsNoBalance() throws Exception {
        submit("SICK", monday, monday.plusDays(4), "Grip").andExpect(status().isCreated())
                .andExpect(jsonPath("$.leave.workingDays").value(5));
    }

    @Test
    void inactiveLeaveTypeIsRejectedWith422() throws Exception {
        LeaveType unpaid = leaveType("UNPAID");
        unpaid.setActive(false);
        leaveTypeRepository.save(unpaid);

        submit("UNPAID", monday, monday, null)
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.code").value("LEAVE_TYPE_INACTIVE"));
    }

    @Test
    void unknownLeaveTypeIsRejectedWith404() throws Exception {
        String body = "{\"leaveTypeId\":999999,\"startDate\":\"" + monday + "\",\"endDate\":\"" + monday + "\"}";

        mockMvc.perform(post("/api/leave-requests").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("LEAVE_TYPE_NOT_FOUND"));
    }

    @Test
    void requestWithoutTokenIsRejectedWith401() throws Exception {
        String body = "{\"leaveTypeId\":1,\"startDate\":\"" + monday + "\",\"endDate\":\"" + monday + "\"}";

        mockMvc.perform(post("/api/leave-requests").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        assertThat(countRows("leave_requests")).isZero();
    }

    // ---- yardımcılar ----

    private ResultActions submit(String typeCode, LocalDate start, LocalDate end, String reason) throws Exception {
        String reasonJson = reason == null ? "null" : "\"" + reason + "\"";
        String body = "{\"leaveTypeId\":" + leaveType(typeCode).getId()
                + ",\"startDate\":\"" + start + "\",\"endDate\":\"" + end + "\",\"reason\":" + reasonJson + "}";
        return mockMvc.perform(post("/api/leave-requests").header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private String bearer(Employee who) throws Exception {
        String body = "{\"email\":\"" + who.getEmail() + "\",\"password\":\"" + PASSWORD + "\"}";
        String json = mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return "Bearer " + JsonPath.read(json, "$.accessToken");
    }
}
