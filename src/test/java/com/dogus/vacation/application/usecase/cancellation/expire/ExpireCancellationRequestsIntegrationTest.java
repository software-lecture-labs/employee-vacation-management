package com.dogus.vacation.application.usecase.cancellation.expire;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doThrow;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import com.dogus.vacation.AbstractIntegrationTest;
import com.dogus.vacation.application.mediator.Mediator;
import com.dogus.vacation.domain.model.Department;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.domain.model.LeaveRequestHistory;
import com.dogus.vacation.domain.model.LeaveType;
import com.dogus.vacation.domain.model.enums.Role;
import com.dogus.vacation.infrastructure.persistence.DepartmentRepository;
import com.dogus.vacation.infrastructure.persistence.EmployeeRepository;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestHistoryRepository;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import com.dogus.vacation.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Gece görevini (FR-31, BR-18, T5) mediator üzerinden, gerçek PostgreSQL ile çalıştırır.
 * Sonuçlar görev bittikten sonra SQL ile okunur.
 *
 * <p>Kurulum: yönetici Ahmet ve ona bağlı Ayşe. Ayşe'nin onaylanmış izinleri için farklı
 * başlangıç günlerinde iptal talepleri açılmış.
 */
class ExpireCancellationRequestsIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    private Mediator mediator;

    @Autowired
    private CancellationRequestExpirer expirer;

    @Autowired
    private DepartmentRepository departmentRepository;

    @Autowired
    private EmployeeRepository employeeRepository;

    @Autowired
    private LeaveRequestRepository leaveRequestRepository;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private Clock clock;

    /**
     * T5 testi bir talebin geçmiş satırının yazıldığı adımı bozar. Servis yalnızca açık bir
     * transaction içinde çağrılabildiği ({@code MANDATORY}) için onun repository'si kullanılır.
     */
    @MockitoSpyBean
    private LeaveRequestHistoryRepository historyRepository;

    private LocalDate today;
    private LeaveType annual;
    private Employee manager;
    private Employee ayse;

    @BeforeEach
    void setUp() {
        today = LocalDate.now(clock);
        annual = leaveType("ANNUAL");
        Department department = departmentRepository.save(TestData.department());
        manager = employeeRepository.save(TestData.employee(department, Role.MANAGER));
        Employee newAyse = TestData.employee(department, Role.EMPLOYEE);
        newAyse.setManager(manager);
        ayse = employeeRepository.save(newAyse);
    }

    @Test
    void expiresRequestsWhoseStartDayHasCome() {
        LeaveRequest startsToday = cancelRequestedLeave(today);
        LeaveRequest startedYesterday = cancelRequestedLeave(today.minusDays(1));
        LeaveRequest startsTomorrow = cancelRequestedLeave(today.plusDays(1));
        LeaveRequest approvedStartingToday = approvedLeave(today);

        ExpireCancellationRequestsResponse result = mediator.send(new ExpireCancellationRequestsRequest());

        assertThat(result.runDate()).isEqualTo(today);
        assertThat(result.expiredIds()).containsExactly(startedYesterday.getId(), startsToday.getId());
        assertThat(result.failedIds()).isEmpty();
        assertThat(statusOf(startsToday)).isEqualTo("CANCEL_REQUEST_EXPIRED");
        assertThat(statusOf(startedYesterday)).isEqualTo("CANCEL_REQUEST_EXPIRED");
        assertThat(statusOf(startsTomorrow)).isEqualTo("CANCEL_REQUESTED");
        assertThat(statusOf(approvedStartingToday)).isEqualTo("APPROVED");
    }

    @Test
    void historyIsWrittenAsSystemActionInTheSameTransaction() {
        LeaveRequest startsToday = cancelRequestedLeave(today);

        mediator.send(new ExpireCancellationRequestsRequest());

        Integer rows = jdbcTemplate.queryForObject("""
                select count(*) from leave_mgmt.leave_request_history
                where leave_request_id = ? and from_status = 'CANCEL_REQUESTED'
                  and to_status = 'CANCEL_REQUEST_EXPIRED' and actor_id is null""",
                Integer.class, startsToday.getId());
        assertThat(rows).isEqualTo(1);
    }

    @Test
    void runningTwiceDoesNothingTheSecondTime() {
        cancelRequestedLeave(today);
        mediator.send(new ExpireCancellationRequestsRequest());
        int historyRows = countRows("leave_request_history");

        ExpireCancellationRequestsResponse second = mediator.send(new ExpireCancellationRequestsRequest());

        assertThat(second.expiredIds()).isEmpty();
        assertThat(countRows("leave_request_history")).isEqualTo(historyRows);
    }

    /**
     * T5 rollback senaryosu: ortadaki talebin geçmiş satırı yazılamaz. Yalnızca onun transaction'ı
     * geri alınır (durum değişikliği de geri döner, geçmiş satırı oluşmaz); önceki ve sonraki
     * talepler sonuçsuz olur.
     */
    @Test
    void failureInOneRequestRollsBackOnlyThatRequest() {
        LeaveRequest first = cancelRequestedLeave(today.minusDays(2));
        LeaveRequest failing = cancelRequestedLeave(today.minusDays(1));
        LeaveRequest last = cancelRequestedLeave(today);
        doThrow(new IllegalStateException("Test: geçmiş satırı yazılamadı"))
                .when(historyRepository)
                .saveAndFlush(argThat((LeaveRequestHistory entry) ->
                        entry != null && failing.getId().equals(entry.getLeaveRequest().getId())));

        ExpireCancellationRequestsResponse result = mediator.send(new ExpireCancellationRequestsRequest());

        assertThat(result.failedIds()).containsExactly(failing.getId());
        assertThat(result.expiredIds()).containsExactly(first.getId(), last.getId());
        assertThat(statusOf(failing)).isEqualTo("CANCEL_REQUESTED");
        assertThat(historyRowsOf(failing)).isZero();
        assertThat(statusOf(first)).isEqualTo("CANCEL_REQUEST_EXPIRED");
        assertThat(statusOf(last)).isEqualTo("CANCEL_REQUEST_EXPIRED");
    }

    /**
     * Her talep kendi transaction'ında işlenir ({@code REQUIRES_NEW}): dışarıda açık bir
     * transaction geri alınsa bile talebin sonucu kalıcıdır.
     */
    @Test
    void eachRequestCommitsInItsOwnTransaction() {
        LeaveRequest startsToday = cancelRequestedLeave(today);

        new TransactionTemplate(transactionManager).executeWithoutResult(outer -> {
            expirer.expire(startsToday.getId(), today);
            outer.setRollbackOnly();
        });

        assertThat(statusOf(startsToday)).isEqualTo("CANCEL_REQUEST_EXPIRED");
    }

    /** Onaylanmış (3 günlük) izin için, başlangıçtan önce açılmış iptal talebi. */
    private LeaveRequest cancelRequestedLeave(LocalDate start) {
        LeaveRequest leave = TestData.leaveRequest(ayse, annual, start, start.plusDays(2), "3");
        LocalDate decidedOn = start.minusDays(10);
        leave.approve(manager, decidedOn, OffsetDateTime.now(clock));
        leave.requestCancellation("Planım değişti", start.minusDays(5), OffsetDateTime.now(clock));
        return leaveRequestRepository.save(leave);
    }

    /** Onaylanmış, iptal talebi olmayan izin: gece görevi dokunmamalı. */
    private LeaveRequest approvedLeave(LocalDate start) {
        LeaveRequest leave = TestData.leaveRequest(ayse, annual, start, start.plusDays(2), "3");
        leave.approve(manager, today, OffsetDateTime.now(clock));
        return leaveRequestRepository.save(leave);
    }

    private String statusOf(LeaveRequest leave) {
        return jdbcTemplate.queryForObject("select status from leave_mgmt.leave_requests where id = ?",
                String.class, leave.getId());
    }

    private int historyRowsOf(LeaveRequest leave) {
        Integer rows = jdbcTemplate.queryForObject(
                "select count(*) from leave_mgmt.leave_request_history where leave_request_id = ?",
                Integer.class, leave.getId());
        return rows == null ? 0 : rows;
    }
}
