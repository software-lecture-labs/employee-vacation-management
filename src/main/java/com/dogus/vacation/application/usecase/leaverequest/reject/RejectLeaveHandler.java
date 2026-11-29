package com.dogus.vacation.application.usecase.leaverequest.reject;

import java.time.Clock;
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
import com.dogus.vacation.domain.service.LeaveHistoryService;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bekleyen izin talebini gerekçeyle reddeder (FR-22, FR-24, BR-09).
 *
 * <p>Durum REJECTED olur, gerekçe talebe ve geçmiş satırına yazılır; ikisi aynı
 * transaction'dadır. Bekleyen talepten gün düşülmediği için bakiye değişmez.
 */
@Component
public class RejectLeaveHandler implements RequestHandler<RejectLeaveRequest, RejectLeaveResponse> {

    private static final Logger log = LoggerFactory.getLogger(RejectLeaveHandler.class);

    private final CurrentUserProvider currentUserProvider;
    private final LeaveRequestRepository leaveRequestRepository;
    private final ApproverResolver approverResolver;
    private final LeaveHistoryService leaveHistoryService;
    private final Clock clock;

    public RejectLeaveHandler(CurrentUserProvider currentUserProvider,
                              LeaveRequestRepository leaveRequestRepository,
                              ApproverResolver approverResolver,
                              LeaveHistoryService leaveHistoryService,
                              Clock clock) {
        this.currentUserProvider = currentUserProvider;
        this.leaveRequestRepository = leaveRequestRepository;
        this.approverResolver = approverResolver;
        this.leaveHistoryService = leaveHistoryService;
        this.clock = clock;
    }

    @Override
    @Transactional
    public RejectLeaveResponse handle(RejectLeaveRequest request) {
        Employee actor = currentUserProvider.currentEmployee();
        LeaveRequest leave = leaveRequestRepository.findById(request.id())
                .orElseThrow(() -> new NotFoundException(ErrorCode.LEAVE_REQUEST_NOT_FOUND));
        approverResolver.checkCanDecide(actor, leave.getEmployee());

        LeaveRequestStatus from = leave.getStatus();
        String reason = request.reason().strip();
        leave.reject(actor, reason, OffsetDateTime.now(clock));
        leaveHistoryService.record(leave, from, actor, reason);

        log.info("İzin talebi reddedildi: talep={}, çalışan={}, reddeden={}",
                leave.getId(), leave.getEmployee().getId(), actor.getId());
        return new RejectLeaveResponse(LeaveRequestMapper.toDetailView(leave));
    }
}
