package com.dogus.vacation.application.usecase.leaverequest.pending;

import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;

import com.dogus.vacation.application.common.CurrentUserProvider;
import com.dogus.vacation.application.common.PageResponse;
import com.dogus.vacation.application.common.mapper.LeaveRequestMapper;
import com.dogus.vacation.application.common.view.PendingApprovalView;
import com.dogus.vacation.application.mediator.RequestHandler;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.domain.model.enums.LeaveRequestStatus;
import com.dogus.vacation.domain.model.enums.Role;
import com.dogus.vacation.domain.policy.CancellationUrgencyPolicy;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Giriş yapan kişinin karar vermesi gereken talepleri listeler (FR-20, FR-30).
 *
 * <p>Listede iki tür iş vardır: bekleyen izin talepleri ({@code PENDING}) ve onaylı izinler
 * için açılmış iptal talepleri ({@code CANCEL_REQUESTED}). Kimin neyi göreceği onay kuralıyla
 * aynıdır (BR-07); kural sorguda uygulanır, böylece sayfalama doğru çalışır. İznine en fazla
 * 3 gün kalan iptal talepleri {@code urgent} işaretlenir.
 */
@Component
public class GetPendingApprovalsHandler
        implements RequestHandler<GetPendingApprovalsRequest, GetPendingApprovalsResponse> {

    /** Başlangıcı en yakın olan üstte. */
    static final Sort ORDER = Sort.by(Sort.Order.asc("startDate"), Sort.Order.asc("id"));

    static final Set<LeaveRequestStatus> WAITING_FOR_DECISION =
            EnumSet.of(LeaveRequestStatus.PENDING, LeaveRequestStatus.CANCEL_REQUESTED);

    private final CurrentUserProvider currentUserProvider;
    private final LeaveRequestRepository leaveRequestRepository;
    private final CancellationUrgencyPolicy urgencyPolicy;
    private final Clock clock;

    public GetPendingApprovalsHandler(CurrentUserProvider currentUserProvider,
                                      LeaveRequestRepository leaveRequestRepository,
                                      CancellationUrgencyPolicy urgencyPolicy,
                                      Clock clock) {
        this.currentUserProvider = currentUserProvider;
        this.leaveRequestRepository = leaveRequestRepository;
        this.urgencyPolicy = urgencyPolicy;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public GetPendingApprovalsResponse handle(GetPendingApprovalsRequest request) {
        Employee actor = currentUserProvider.currentEmployee();
        LocalDate today = LocalDate.now(clock);
        var page = leaveRequestRepository.findDecidableBy(actor, actor.getRole() == Role.HR, Role.HR,
                WAITING_FOR_DECISION, PageRequest.of(request.page(), request.size(), ORDER));
        return new GetPendingApprovalsResponse(PageResponse.of(page, leave -> toView(leave, today)));
    }

    private PendingApprovalView toView(LeaveRequest leave, LocalDate today) {
        boolean cancellation = leave.getStatus() == LeaveRequestStatus.CANCEL_REQUESTED;
        return new PendingApprovalView(
                cancellation ? PendingApprovalView.Kind.CANCELLATION_REQUEST : PendingApprovalView.Kind.LEAVE_REQUEST,
                LeaveRequestMapper.toView(leave),
                cancellation ? leave.getCancelRequestReason() : null,
                urgencyPolicy.isUrgent(leave, today));
    }
}
