package com.dogus.vacation.application.usecase.leaverequest.approve;

import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;

import com.dogus.vacation.application.common.CurrentUserProvider;
import com.dogus.vacation.application.common.mapper.LeaveRequestMapper;
import com.dogus.vacation.application.mediator.RequestHandler;
import com.dogus.vacation.domain.exception.ErrorCode;
import com.dogus.vacation.domain.exception.NotFoundException;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.domain.model.enums.LeaveRequestStatus;
import com.dogus.vacation.domain.policy.ApproverResolver;
import com.dogus.vacation.domain.service.LeaveBalanceService;
import com.dogus.vacation.domain.service.LeaveHistoryService;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bekleyen izin talebini onaylar (FR-21, FR-24, BR-05, T1).
 *
 * <p>Üç adım tek transaction'dadır: durum APPROVED olur, geçmişe satır yazılır, günler
 * bakiyeden düşülür. Bakiye adımı hata verirse (örneğin talep açıldıktan sonra başka bir izin
 * onaylandı ve gün kalmadı) hepsi geri alınır: talep PENDING kalır, geçmiş satırı ve bakiye
 * hareketi oluşmaz. Aynı talebi iki kişi aynı anda onaylarsa talebin {@code @Version} alanı
 * ikincisini durdurur (409, NFR-08).
 */
@Component
public class ApproveLeaveHandler implements RequestHandler<ApproveLeaveRequest, ApproveLeaveResponse> {

    private static final Logger log = LoggerFactory.getLogger(ApproveLeaveHandler.class);

    private final CurrentUserProvider currentUserProvider;
    private final LeaveRequestRepository leaveRequestRepository;
    private final ApproverResolver approverResolver;
    private final LeaveHistoryService leaveHistoryService;
    private final LeaveBalanceService leaveBalanceService;
    private final Clock clock;

    public ApproveLeaveHandler(CurrentUserProvider currentUserProvider,
                               LeaveRequestRepository leaveRequestRepository,
                               ApproverResolver approverResolver,
                               LeaveHistoryService leaveHistoryService,
                               LeaveBalanceService leaveBalanceService,
                               Clock clock) {
        this.currentUserProvider = currentUserProvider;
        this.leaveRequestRepository = leaveRequestRepository;
        this.approverResolver = approverResolver;
        this.leaveHistoryService = leaveHistoryService;
        this.leaveBalanceService = leaveBalanceService;
        this.clock = clock;
    }

    @Override
    @Transactional
    public ApproveLeaveResponse handle(ApproveLeaveRequest request) {
        Employee actor = currentUserProvider.currentEmployee();
        LeaveRequest leave = leaveRequestRepository.findById(request.id())
                .orElseThrow(() -> new NotFoundException(ErrorCode.LEAVE_REQUEST_NOT_FOUND));
        approverResolver.checkCanDecide(actor, leave.getEmployee());

        LeaveRequestStatus from = leave.getStatus();
        leave.approve(actor, LocalDate.now(clock), OffsetDateTime.now(clock));
        leaveHistoryService.record(leave, from, actor, null);
        leaveBalanceService.deduct(leave, actor);

        log.info("İzin talebi onaylandı: talep={}, çalışan={}, gün={}, onaylayan={}",
                leave.getId(), leave.getEmployee().getId(), leave.getWorkingDays(), actor.getId());
        return new ApproveLeaveResponse(LeaveRequestMapper.toDetailView(leave));
    }
}
