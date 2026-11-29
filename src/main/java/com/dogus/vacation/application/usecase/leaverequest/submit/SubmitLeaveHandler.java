package com.dogus.vacation.application.usecase.leaverequest.submit;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.dogus.vacation.application.common.CurrentUserProvider;
import com.dogus.vacation.application.common.mapper.LeaveRequestMapper;
import com.dogus.vacation.application.mediator.RequestHandler;
import com.dogus.vacation.application.mediator.ValidationError;
import com.dogus.vacation.application.mediator.ValidationException;
import com.dogus.vacation.domain.exception.BusinessException;
import com.dogus.vacation.domain.exception.ErrorCode;
import com.dogus.vacation.domain.exception.NotFoundException;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.domain.model.LeaveType;
import com.dogus.vacation.domain.model.enums.LeaveRequestStatus;
import com.dogus.vacation.domain.policy.WorkingDayCalculator;
import com.dogus.vacation.domain.service.LeaveBalanceService;
import com.dogus.vacation.domain.service.LeaveHistoryService;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import com.dogus.vacation.infrastructure.persistence.LeaveTypeRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Giriş yapan çalışan için yeni izin talebi açar (FR-14). Talep {@code PENDING} başlar ve
 * aynı transaction'da geçmişe ilk satırı yazılır (BR-16).
 *
 * <p>Tarih kuralları {@link SubmitLeaveValidator}'da kontrol edilmiştir. Burada sırayla:
 * <ol>
 *   <li>Çalışan aktif olmalı (BR-10).</li>
 *   <li>İzin türü var ve aktif olmalı.</li>
 *   <li>Aralıkta en az 1, en fazla 30 iş günü olmalı (BR-01, BR-06) → değilse 400.</li>
 *   <li>Çalışanın bu aralıkla kesişen geçerli bir talebi olmamalı (FR-17) → 409.</li>
 *   <li>Yıllık sınırı olan türde (mazeret) yılın toplamı sınırı aşmamalı (BR-04) → 422.</li>
 *   <li>Bakiyeden düşen türde kalan gün yetmeli (FR-16, BR-05) → 422.</li>
 * </ol>
 * Bakiye burada düşülmez; düşüm onayda yapılır (T1) ve bakiye orada bir kez daha kontrol edilir.
 */
@Component
public class SubmitLeaveHandler implements RequestHandler<SubmitLeaveRequest, SubmitLeaveResponse> {

    /** Bir talepteki en fazla iş günü (BR-06). */
    static final int MAX_WORKING_DAYS = 30;

    /** Günleri hâlâ "kullanılmış veya kullanılacak" sayılan durumlar: çakışma ve sınır bunlara bakar. */
    static final Set<LeaveRequestStatus> ACTIVE_STATUSES = EnumSet.of(
            LeaveRequestStatus.PENDING,
            LeaveRequestStatus.APPROVED,
            LeaveRequestStatus.CANCEL_REQUESTED,
            LeaveRequestStatus.CANCEL_REQUEST_EXPIRED);

    private final CurrentUserProvider currentUserProvider;
    private final LeaveTypeRepository leaveTypeRepository;
    private final LeaveRequestRepository leaveRequestRepository;
    private final WorkingDayCalculator workingDayCalculator;
    private final LeaveBalanceService leaveBalanceService;
    private final LeaveHistoryService leaveHistoryService;

    public SubmitLeaveHandler(CurrentUserProvider currentUserProvider,
                              LeaveTypeRepository leaveTypeRepository,
                              LeaveRequestRepository leaveRequestRepository,
                              WorkingDayCalculator workingDayCalculator,
                              LeaveBalanceService leaveBalanceService,
                              LeaveHistoryService leaveHistoryService) {
        this.currentUserProvider = currentUserProvider;
        this.leaveTypeRepository = leaveTypeRepository;
        this.leaveRequestRepository = leaveRequestRepository;
        this.workingDayCalculator = workingDayCalculator;
        this.leaveBalanceService = leaveBalanceService;
        this.leaveHistoryService = leaveHistoryService;
    }

    @Override
    @Transactional
    public SubmitLeaveResponse handle(SubmitLeaveRequest request) {
        Employee employee = currentUserProvider.currentEmployee();
        if (!employee.isActive()) {
            throw new BusinessException(ErrorCode.INACTIVE_EMPLOYEE);
        }
        LeaveType leaveType = leaveTypeRepository.findById(request.leaveTypeId())
                .orElseThrow(() -> new NotFoundException(ErrorCode.LEAVE_TYPE_NOT_FOUND));
        if (!leaveType.isActive()) {
            throw new BusinessException(ErrorCode.LEAVE_TYPE_INACTIVE);
        }

        LocalDate start = request.startDate();
        LocalDate end = request.endDate();
        BigDecimal days = BigDecimal.valueOf(countWorkingDays(start, end));

        if (leaveRequestRepository.existsOverlapping(employee, start, end, ACTIVE_STATUSES)) {
            throw new BusinessException(ErrorCode.OVERLAPPING_LEAVE_REQUEST);
        }
        checkAnnualLimit(employee, leaveType, start.getYear(), days);
        leaveBalanceService.checkSufficient(employee, leaveType, start.getYear(), days);

        LeaveRequest leave = leaveRequestRepository.save(
                new LeaveRequest(employee, leaveType, start, end, days, normalize(request.reason())));
        leaveHistoryService.record(leave, null, employee, null);
        return new SubmitLeaveResponse(LeaveRequestMapper.toDetailView(leave));
    }

    private int countWorkingDays(LocalDate start, LocalDate end) {
        int days = workingDayCalculator.count(start, end);
        if (days == 0) {
            throw new ValidationException(List.of(new ValidationError("endDate",
                    "Seçilen tarihler arasında iş günü yok; hafta sonu için izin gerekmez.")));
        }
        if (days > MAX_WORKING_DAYS) {
            throw new ValidationException(List.of(new ValidationError("endDate",
                    "Bir talep en fazla " + MAX_WORKING_DAYS + " iş günü olabilir; seçilen aralık "
                            + days + " iş günü.")));
        }
        return days;
    }

    /** Yıllık sınırı olan türde (örneğin mazeret, 5 gün) bu yılın onaylı ve bekleyen talepleri dahil kontrol. */
    private void checkAnnualLimit(Employee employee, LeaveType leaveType, int year, BigDecimal days) {
        BigDecimal limit = leaveType.getAnnualLimitDays();
        if (limit == null) {
            return;
        }
        BigDecimal alreadyTaken = leaveRequestRepository.sumWorkingDays(employee, leaveType, ACTIVE_STATUSES,
                LocalDate.of(year, 1, 1), LocalDate.of(year, 12, 31));
        if (alreadyTaken.add(days).compareTo(limit) > 0) {
            throw new BusinessException(ErrorCode.EXCUSE_LEAVE_LIMIT_EXCEEDED,
                    leaveType.getName() + " yılda en fazla " + limit.stripTrailingZeros().toPlainString()
                            + " gün kullanılabilir; bu yıl onaylı veya bekleyen "
                            + alreadyTaken.stripTrailingZeros().toPlainString() + " gün var, talep "
                            + days.toPlainString() + " gün.");
        }
    }

    private static String normalize(String reason) {
        return (reason == null || reason.isBlank()) ? null : reason.strip();
    }
}
