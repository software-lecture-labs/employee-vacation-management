package com.dogus.vacation.application.usecase.leaverequest.detail;

import com.dogus.vacation.application.common.CurrentUserProvider;
import com.dogus.vacation.application.common.mapper.HistoryEntryMapper;
import com.dogus.vacation.application.common.mapper.LeaveRequestMapper;
import com.dogus.vacation.application.mediator.RequestHandler;
import com.dogus.vacation.domain.exception.ErrorCode;
import com.dogus.vacation.domain.exception.ForbiddenActionException;
import com.dogus.vacation.domain.exception.NotFoundException;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.domain.model.enums.Role;
import com.dogus.vacation.domain.policy.ApproverResolver;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestHistoryRepository;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bir talebin ayrıntısını ve geçmişini döner (FR-19).
 *
 * <p>Kimler görebilir: talep sahibi, talep sahibinin yöneticisi, talebe karar verebilecek kişi
 * ({@link ApproverResolver}) ve İK. Diğerleri 403 alır; böylece bir çalışan id deneyerek
 * başkasının iznini göremez.
 */
@Component
public class GetLeaveDetailHandler implements RequestHandler<GetLeaveDetailRequest, GetLeaveDetailResponse> {

    private final CurrentUserProvider currentUserProvider;
    private final LeaveRequestRepository leaveRequestRepository;
    private final LeaveRequestHistoryRepository historyRepository;
    private final ApproverResolver approverResolver;

    public GetLeaveDetailHandler(CurrentUserProvider currentUserProvider,
                                 LeaveRequestRepository leaveRequestRepository,
                                 LeaveRequestHistoryRepository historyRepository,
                                 ApproverResolver approverResolver) {
        this.currentUserProvider = currentUserProvider;
        this.leaveRequestRepository = leaveRequestRepository;
        this.historyRepository = historyRepository;
        this.approverResolver = approverResolver;
    }

    @Override
    @Transactional(readOnly = true)
    public GetLeaveDetailResponse handle(GetLeaveDetailRequest request) {
        Employee viewer = currentUserProvider.currentEmployee();
        LeaveRequest leave = leaveRequestRepository.findById(request.id())
                .orElseThrow(() -> new NotFoundException(ErrorCode.LEAVE_REQUEST_NOT_FOUND));
        if (!canView(viewer, leave)) {
            throw new ForbiddenActionException();
        }
        return new GetLeaveDetailResponse(
                LeaveRequestMapper.toDetailView(leave),
                historyRepository.findByLeaveRequestOrderByOccurredAtAscIdAsc(leave).stream()
                        .map(HistoryEntryMapper::toView)
                        .toList());
    }

    private boolean canView(Employee viewer, LeaveRequest leave) {
        Employee owner = leave.getEmployee();
        return leave.isOwnedBy(viewer)
                || viewer.getRole() == Role.HR
                || viewer.equals(owner.getManager())
                || approverResolver.canDecide(viewer, owner);
    }
}
