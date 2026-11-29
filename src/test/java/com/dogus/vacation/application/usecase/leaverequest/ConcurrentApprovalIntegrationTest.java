package com.dogus.vacation.application.usecase.leaverequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.dogus.vacation.AbstractIntegrationTest;
import com.dogus.vacation.application.common.CurrentUserProvider;
import com.dogus.vacation.application.mediator.Mediator;
import com.dogus.vacation.application.usecase.leaverequest.approve.ApproveLeaveRequest;
import com.dogus.vacation.domain.model.Department;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.domain.model.LeaveType;
import com.dogus.vacation.domain.model.enums.Role;
import com.dogus.vacation.domain.policy.ApproverResolver;
import com.dogus.vacation.infrastructure.persistence.DepartmentRepository;
import com.dogus.vacation.infrastructure.persistence.EmployeeRepository;
import com.dogus.vacation.infrastructure.persistence.LeaveBalanceRepository;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import com.dogus.vacation.support.TestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * Rollback senaryosu C (NFR-08): iki İK aynı talebi aynı anda onaylar.
 *
 * <p>İki onay da talebi okuyup yetki kontrolünden geçtikten sonra bir engelde ({@link CyclicBarrier})
 * buluşur; böylece ikisi de talebi aynı sürümde ({@code @Version}) görmüş olur. Önce yazan
 * kazanır; ikincisinin güncellemesi sürüm tutmadığı için {@link OptimisticLockingFailureException}
 * ile durur (API'de 409 {@code CONCURRENT_UPDATE}) ve onun transaction'ı tamamen geri alınır.
 * Sonuç: talep bir kez onaylanır, bakiye bir kez düşer, tek geçmiş satırı ve tek bakiye hareketi.
 */
class ConcurrentApprovalIntegrationTest extends AbstractIntegrationTest {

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

    /** Yetki kontrolü gerçek çalışır; ardından iki onay burada birbirini bekler. */
    @MockitoSpyBean
    private ApproverResolver approverResolver;

    private final ThreadLocal<Employee> actor = new ThreadLocal<>();
    private final CyclicBarrier bothHaveReadTheRequest = new CyclicBarrier(2);
    private ExecutorService executor;

    private LeaveType annual;
    private Employee hr1;
    private Employee hr2;
    private Employee deniz;

    @BeforeEach
    void setUp() {
        LocalDate start = LocalDate.now(clock).plusDays(10);
        annual = leaveType("ANNUAL");
        Department department = departmentRepository.save(TestData.department());
        hr1 = employeeRepository.save(TestData.employee(department, Role.HR));
        hr2 = employeeRepository.save(TestData.employee(department, Role.HR));
        deniz = employeeRepository.save(TestData.employee(department, Role.EMPLOYEE));
        balanceRepository.save(TestData.balance(deniz, annual, start.getYear(), "14"));
        leaveRequestRepository.save(TestData.leaveRequest(deniz, annual, start, start.plusDays(2), "3"));

        when(currentUser.currentEmployee()).thenAnswer(invocation -> actor.get());
        doAnswer(invocation -> {
            invocation.callRealMethod();
            bothHaveReadTheRequest.await(10, TimeUnit.SECONDS);
            return null;
        }).when(approverResolver).checkCanDecide(any(), any());
        executor = Executors.newFixedThreadPool(2);
    }

    @AfterEach
    void tearDown() {
        executor.shutdownNow();
    }

    @Test
    void scenarioC_twoHrApproveTheSameRequestAtOnceAndOnlyOneWins() throws Exception {
        long leaveId = leaveRequestRepository.findAll().getFirst().getId();

        List<Future<Throwable>> results = new ArrayList<>();
        for (Employee hr : List.of(hr1, hr2)) {
            results.add(executor.submit(() -> approveAs(hr, leaveId)));
        }
        List<Throwable> outcomes = new ArrayList<>();
        for (Future<Throwable> result : results) {
            outcomes.add(result.get(30, TimeUnit.SECONDS));
        }

        assertThat(outcomes).filteredOn(e -> e == null).hasSize(1);
        assertThat(outcomes).filteredOn(e -> e != null).singleElement()
                .isInstanceOf(OptimisticLockingFailureException.class);

        assertThat(jdbcTemplate.queryForObject(
                "select status from leave_mgmt.leave_requests where id = ?", String.class, leaveId))
                .isEqualTo("APPROVED");
        assertThat(jdbcTemplate.queryForObject(
                "select used_days from leave_mgmt.leave_balances where employee_id = ? and leave_type_id = ?",
                BigDecimal.class, deniz.getId(), annual.getId()))
                .isEqualByComparingTo("3");
        assertThat(countRows("leave_request_history")).isEqualTo(1);
        assertThat(countRows("balance_transactions")).isEqualTo(1);
    }

    /** Onayı verilen İK olarak çalıştırır; hata olursa onu döndürür, başarılıysa {@code null}. */
    private Throwable approveAs(Employee hr, long leaveId) {
        actor.set(hr);
        try {
            mediator.send(new ApproveLeaveRequest(leaveId));
            return null;
        } catch (Throwable e) {
            return e;
        } finally {
            actor.remove();
        }
    }
}
