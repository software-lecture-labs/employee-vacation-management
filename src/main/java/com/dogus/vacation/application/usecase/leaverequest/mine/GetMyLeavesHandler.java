package com.dogus.vacation.application.usecase.leaverequest.mine;

import com.dogus.vacation.application.common.CurrentUserProvider;
import com.dogus.vacation.application.common.PageResponse;
import com.dogus.vacation.application.common.mapper.LeaveRequestMapper;
import com.dogus.vacation.application.mediator.RequestHandler;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Giriş yapan çalışanın kendi taleplerini sayfalı listeler (FR-19). Başkasının talebi hiçbir
 * koşulda bu listeye girmez; çalışan id'si istekte değil, token'dadır.
 */
@Component
public class GetMyLeavesHandler implements RequestHandler<GetMyLeavesRequest, GetMyLeavesResponse> {

    /** En yeni izin üstte; aynı başlangıçta önce açılan önce. */
    static final Sort ORDER = Sort.by(Sort.Order.desc("startDate"), Sort.Order.desc("id"));

    private final CurrentUserProvider currentUserProvider;
    private final LeaveRequestRepository leaveRequestRepository;

    public GetMyLeavesHandler(CurrentUserProvider currentUserProvider, LeaveRequestRepository leaveRequestRepository) {
        this.currentUserProvider = currentUserProvider;
        this.leaveRequestRepository = leaveRequestRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public GetMyLeavesResponse handle(GetMyLeavesRequest request) {
        Employee employee = currentUserProvider.currentEmployee();
        PageRequest pageRequest = PageRequest.of(request.page(), request.size(), ORDER);
        Page<LeaveRequest> page = (request.status() == null)
                ? leaveRequestRepository.findByEmployee(employee, pageRequest)
                : leaveRequestRepository.findByEmployeeAndStatus(employee, request.status(), pageRequest);
        return new GetMyLeavesResponse(PageResponse.of(page, LeaveRequestMapper::toView));
    }
}
