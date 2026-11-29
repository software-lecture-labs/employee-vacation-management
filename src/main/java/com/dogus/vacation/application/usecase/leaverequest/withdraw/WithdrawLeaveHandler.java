package com.dogus.vacation.application.usecase.leaverequest.withdraw;

import com.dogus.vacation.application.common.CurrentUserProvider;
import com.dogus.vacation.application.common.mapper.LeaveRequestMapper;
import com.dogus.vacation.application.mediator.RequestHandler;
import com.dogus.vacation.domain.exception.ErrorCode;
import com.dogus.vacation.domain.exception.ForbiddenActionException;
import com.dogus.vacation.domain.exception.NotFoundException;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.domain.model.enums.LeaveRequestStatus;
import com.dogus.vacation.domain.service.LeaveHistoryService;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Talep sahibinin bekleyen talebini geri çeker (FR-18, BR-14).
 *
 * <ul>
 *   <li>Olmayan talep 404.</li>
 *   <li>Talep başkasınınsa 403: yönetici veya İK bile başkasının talebini geri çekemez.</li>
 *   <li>Talep bekleyen değilse 409 (geçiş kuralı {@link LeaveRequest#withdraw()}'da).</li>
 * </ul>
 * Durum değişikliği ve geçmiş satırı aynı transaction'da yazılır (BR-16). Bakiye değişmez,
 * çünkü bekleyen talepten gün düşülmemiştir.
 */
@Component
public class WithdrawLeaveHandler implements RequestHandler<WithdrawLeaveRequest, WithdrawLeaveResponse> {

    private final CurrentUserProvider currentUserProvider;
    private final LeaveRequestRepository leaveRequestRepository;
    private final LeaveHistoryService leaveHistoryService;

    public WithdrawLeaveHandler(CurrentUserProvider currentUserProvider,
                                LeaveRequestRepository leaveRequestRepository,
                                LeaveHistoryService leaveHistoryService) {
        this.currentUserProvider = currentUserProvider;
        this.leaveRequestRepository = leaveRequestRepository;
        this.leaveHistoryService = leaveHistoryService;
    }

    @Override
    @Transactional
    public WithdrawLeaveResponse handle(WithdrawLeaveRequest request) {
        Employee employee = currentUserProvider.currentEmployee();
        LeaveRequest leave = leaveRequestRepository.findById(request.id())
                .orElseThrow(() -> new NotFoundException(ErrorCode.LEAVE_REQUEST_NOT_FOUND));
        if (!leave.isOwnedBy(employee)) {
            throw new ForbiddenActionException();
        }
        LeaveRequestStatus from = leave.getStatus();
        leave.withdraw();
        leaveHistoryService.record(leave, from, employee, null);
        return new WithdrawLeaveResponse(LeaveRequestMapper.toDetailView(leave));
    }
}
