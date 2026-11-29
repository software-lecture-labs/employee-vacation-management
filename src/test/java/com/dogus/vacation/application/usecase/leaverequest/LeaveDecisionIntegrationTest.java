package com.dogus.vacation.application.usecase.leaverequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import com.dogus.vacation.AbstractIntegrationTest;
import com.dogus.vacation.application.common.CurrentUserProvider;
import com.dogus.vacation.application.mediator.Mediator;
import com.dogus.vacation.application.mediator.ValidationError;
import com.dogus.vacation.application.mediator.ValidationException;
import com.dogus.vacation.application.usecase.leaverequest.approve.ApproveLeaveRequest;
import com.dogus.vacation.application.usecase.leaverequest.approve.ApproveLeaveResponse;
import com.dogus.vacation.application.usecase.leaverequest.reject.RejectLeaveRequest;
import com.dogus.vacation.application.usecase.leaverequest.reject.RejectLeaveResponse;
import com.dogus.vacation.domain.exception.BusinessException;
import com.dogus.vacation.domain.exception.ErrorCode;
import com.dogus.vacation.domain.model.Department;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.domain.model.LeaveRequestHistory;
import com.dogus.vacation.domain.model.LeaveType;
import com.dogus.vacation.domain.model.enums.LeaveRequestStatus;
import com.dogus.vacation.domain.model.enums.Role;
import com.dogus.vacation.infrastructure.persistence.DepartmentRepository;
import com.dogus.vacation.infrastructure.persistence.EmployeeRepository;
import com.dogus.vacation.infrastructure.persistence.LeaveBalanceRepository;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestHistoryRepository;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import com.dogus.vacation.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Onay ve red akışını (FR-21, FR-22, FR-24; BR-05, BR-07, BR-09; T1) mediator üzerinden,
 * gerçek PostgreSQL ile çalıştırır. Rollback senaryoları A ve B buradadır.
 *
 * <p>Kurulum: yönetici Ahmet ve ona bağlı Ayşe; başka bir yönetici; iki İK. Ayşe'nin bu izin
 * yılı için 5 günlük yıllık izin bakiyesi var. İşlemi yapan kişi {@link CurrentUserProvider}
 * sahtesiyle verilir; sonuçlar transaction kapandıktan sonra SQL ile okunur.
 */
class LeaveDecisionIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private Mediator mediator;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private LeaveBalanceRepository balanceRepository;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private Clock clock;

    @MockitoBean
    private CurrentUserProvider currentUser;

    /**
     * Senaryo B geçmiş satırının yazıldığı adımı bozar. Servisin kendisi değil repository'si
     * kullanılır: servis yalnızca açık bir transaction içinde çağrılabildiği ({@code MANDATORY})
     * için testten doğrudan ayarlanamaz (TEST_PLAN bölüm 6).
     */
    @MockitoSpyBean
    private LeaveRequestHistoryRepository historyRepository;

    private LocalDate start;
    private LeaveType annual;
    private Employee hr1;
    private Employee manager;
    private Employee otherManager;
    private Employee ayse;

    @BeforeEach
    void setUp() {
        start = LocalDate.now(clock).plusDays(10);
        annual = leaveType("ANNUAL");
        Department department = departmentRepository.save(TestData.department());
        hr1 = employeeRepository.save(TestData.employee(department, Role.HR));
        employeeRepository.save(TestData.employee(department, Role.HR));
        manager = employeeRepository.save(TestData.employee(department, Role.MANAGER));
        otherManager = employeeRepository.save(TestData.employee(department, Role.MANAGER));
        Employee newAyse = TestData.employee(department, Role.EMPLOYEE);
        newAyse.setManager(manager);
        ayse = employeeRepository.save(newAyse);
        balanceRepository.save(TestData.balance(ayse, annual, start.getYear(), "5"));
    }

    // ---- FR-21: onay ve bakiye düşümü (T1) ----

    @Test
    void theManagerApprovesAndTheDaysAreDeductedInTheSameTransaction() {
        LeaveRequest leave = pending(ayse, annual, start, "3");
        actingAs(manager);

        ApproveLeaveResponse response = mediator.send(new ApproveLeaveRequest(leave.getId()));

        assertThat(response.leave().status()).isEqualTo(LeaveRequestStatus.APPROVED);
        assertThat(response.leave().approver().id()).isEqualTo(manager.getId());
        assertThat(response.leave().decidedAt()).isNotNull();
        assertThat(statusOf(leave)).isEqualTo("APPROVED");
        assertThat(history(leave)).singleElement().satisfies(row -> {
            assertThat(row.get("from_status")).isEqualTo("PENDING");
            assertThat(row.get("to_status")).isEqualTo("APPROVED");
            assertThat(((Number) row.get("actor_id")).longValue()).isEqualTo(manager.getId());
        });
        assertThat(usedDays(ayse)).isEqualByComparingTo("3");
        assertThat(transactionsOf(leave)).containsExactly("DEDUCTION");
    }

    @Test
    void approvingASickLeaveDoesNotTouchTheBalance() {
        LeaveRequest leave = pending(ayse, leaveType("SICK"), start, "2");
        actingAs(manager);

        mediator.send(new ApproveLeaveRequest(leave.getId()));

        assertThat(statusOf(leave)).isEqualTo("APPROVED");
        assertThat(usedDays(ayse)).isEqualByComparingTo("0");
        assertThat(transactionsOf(leave)).isEmpty();
    }

    @Test
    void hrApprovesTheRequestOfAnEmployeeWithoutAManager() {
        Employee deniz = employeeRepository.save(TestData.employee(departmentRepository.save(TestData.department()),
                Role.EMPLOYEE));
        LeaveRequest leave = pending(deniz, leaveType("SICK"), start, "1");
        actingAs(hr1);

        mediator.send(new ApproveLeaveRequest(leave.getId()));

        assertThat(statusOf(leave)).isEqualTo("APPROVED");
    }

    // ---- FR-24 ve BR-07: kim karar verebilir ----

    @Test
    void nobodyCanApproveTheirOwnRequest() {
        LeaveRequest leave = pending(hr1, leaveType("SICK"), start, "1");
        actingAs(hr1);

        assertThatThrownBy(() -> mediator.send(new ApproveLeaveRequest(leave.getId())))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.SELF_APPROVAL_NOT_ALLOWED));

        assertThat(statusOf(leave)).isEqualTo("PENDING");
        assertThat(history(leave)).isEmpty();
    }

    @Test
    void anotherManagerCannotApprove() {
        LeaveRequest leave = pending(ayse, annual, start, "3");
        actingAs(otherManager);

        assertThatThrownBy(() -> mediator.send(new ApproveLeaveRequest(leave.getId())))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.ACTION_NOT_ALLOWED));
        assertThat(statusOf(leave)).isEqualTo("PENDING");
    }

    @Test
    void hrCannotApproveWhileTheEmployeesManagerIsActive() {
        LeaveRequest leave = pending(ayse, annual, start, "3");
        actingAs(hr1);

        assertThatThrownBy(() -> mediator.send(new ApproveLeaveRequest(leave.getId())))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.ACTION_NOT_ALLOWED));
    }

    @Test
    void anApprovedRequestCannotBeApprovedAgainAndTheBalanceIsDeductedOnce() {
        LeaveRequest leave = pending(ayse, annual, start, "3");
        actingAs(manager);
        mediator.send(new ApproveLeaveRequest(leave.getId()));

        assertThatThrownBy(() -> mediator.send(new ApproveLeaveRequest(leave.getId())))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.INVALID_STATUS_TRANSITION));
        assertThat(usedDays(ayse)).isEqualByComparingTo("3");
        assertThat(history(leave)).hasSize(1);
    }

    @Test
    void anUnknownRequestIsNotFound() {
        actingAs(manager);

        assertThatThrownBy(() -> mediator.send(new ApproveLeaveRequest(999_999L)))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.LEAVE_REQUEST_NOT_FOUND));
    }

    // ---- T1 rollback ----

    /**
     * Senaryo A (BR-05): bakiye 5 gün, 3'er günlük iki talep açılışta geçmiş. Biri onaylanınca 2
     * gün kalır; ikincinin onayında bakiye adımı hata verir ve o ana kadar yazılan durum ve
     * geçmiş satırı geri alınır.
     */
    @Test
    void scenarioA_whenTheBalanceNoLongerCoversTheRequestTheApprovalIsRolledBack() {
        LeaveRequest first = pending(ayse, annual, start, "3");
        LeaveRequest second = pending(ayse, annual, start, "3");
        actingAs(manager);
        mediator.send(new ApproveLeaveRequest(first.getId()));

        assertThatThrownBy(() -> mediator.send(new ApproveLeaveRequest(second.getId())))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.INSUFFICIENT_BALANCE));

        assertThat(statusOf(second)).isEqualTo("PENDING");
        assertThat(history(second)).isEmpty();
        assertThat(transactionsOf(second)).isEmpty();
        assertThat(usedDays(ayse)).isEqualByComparingTo("3");
    }

    /** Senaryo B (BR-16): geçmiş satırı yazılamazsa durum, bakiye ve hareket tablosu baştaki gibi. */
    @Test
    void scenarioB_whenTheHistoryCannotBeWrittenNothingChanges() {
        LeaveRequest leave = pending(ayse, annual, start, "3");
        doThrow(new IllegalStateException("Test için geçmiş adımında hata"))
                .when(historyRepository).saveAndFlush(any(LeaveRequestHistory.class));
        actingAs(manager);

        assertThatThrownBy(() -> mediator.send(new ApproveLeaveRequest(leave.getId())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Test için geçmiş adımında hata");

        assertThat(statusOf(leave)).isEqualTo("PENDING");
        assertThat(history(leave)).isEmpty();
        assertThat(transactionsOf(leave)).isEmpty();
        assertThat(usedDays(ayse)).isEqualByComparingTo("0");
    }

    // ---- FR-22: gerekçeli red ----

    @Test
    void theManagerRejectsWithAReasonAndTheBalanceDoesNotChange() {
        LeaveRequest leave = pending(ayse, annual, start, "3");
        actingAs(manager);

        RejectLeaveResponse response = mediator.send(new RejectLeaveRequest(leave.getId(), "  Ekip o hafta yoğun "));

        assertThat(response.leave().status()).isEqualTo(LeaveRequestStatus.REJECTED);
        assertThat(response.leave().decisionNote()).isEqualTo("Ekip o hafta yoğun");
        assertThat(history(leave)).singleElement().satisfies(row -> {
            assertThat(row.get("to_status")).isEqualTo("REJECTED");
            assertThat(row.get("note")).isEqualTo("Ekip o hafta yoğun");
        });
        assertThat(usedDays(ayse)).isEqualByComparingTo("0");
        assertThat(transactionsOf(leave)).isEmpty();
    }

    @Test
    void aRejectionWithoutAReasonIsRefused() {
        LeaveRequest leave = pending(ayse, annual, start, "3");
        actingAs(manager);

        assertThatThrownBy(() -> mediator.send(new RejectLeaveRequest(leave.getId(), "   ")))
                .isInstanceOf(ValidationException.class)
                .extracting(e -> ((ValidationException) e).getErrors().stream().map(ValidationError::field).toList())
                .isEqualTo(List.of("reason"));
        assertThat(statusOf(leave)).isEqualTo("PENDING");
    }

    @Test
    void nobodyCanRejectTheirOwnRequest() {
        LeaveRequest leave = pending(hr1, leaveType("SICK"), start, "1");
        actingAs(hr1);

        assertThatThrownBy(() -> mediator.send(new RejectLeaveRequest(leave.getId(), "Vazgeçtim")))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.SELF_APPROVAL_NOT_ALLOWED));
        assertThat(statusOf(leave)).isEqualTo("PENDING");
    }

    @Test
    void aRejectedRequestCannotBeApprovedLater() {
        LeaveRequest leave = pending(ayse, annual, start, "3");
        actingAs(manager);
        mediator.send(new RejectLeaveRequest(leave.getId(), "Ekip o hafta yoğun"));

        assertThatThrownBy(() -> mediator.send(new ApproveLeaveRequest(leave.getId())))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.INVALID_STATUS_TRANSITION));
        assertThat(usedDays(ayse)).isEqualByComparingTo("0");
    }

    // ---- yardımcılar ----

    private LeaveRequest pending(Employee owner, LeaveType type, LocalDate from, String days) {
        return leaveRequestRepository.save(TestData.leaveRequest(owner, type, from, from.plusDays(2), days));
    }

    private void actingAs(Employee actor) {
        when(currentUser.currentEmployee()).thenReturn(actor);
    }

    private String statusOf(LeaveRequest leave) {
        return jdbcTemplate.queryForObject("select status from leave_mgmt.leave_requests where id = ?",
                String.class, leave.getId());
    }

    private BigDecimal usedDays(Employee employee) {
        return jdbcTemplate.queryForObject(
                "select used_days from leave_mgmt.leave_balances where employee_id = ? and leave_type_id = ?",
                BigDecimal.class, employee.getId(), annual.getId());
    }

    private List<Map<String, Object>> history(LeaveRequest leave) {
        return jdbcTemplate.queryForList("""
                select from_status, to_status, actor_id, note from leave_mgmt.leave_request_history
                where leave_request_id = ? order by id""", leave.getId());
    }

    private List<String> transactionsOf(LeaveRequest leave) {
        return jdbcTemplate.queryForList("""
                select type from leave_mgmt.balance_transactions where leave_request_id = ?""",
                String.class, leave.getId());
    }

    private static ErrorCode codeOf(Throwable e) {
        return ((BusinessException) e).getErrorCode();
    }
}
