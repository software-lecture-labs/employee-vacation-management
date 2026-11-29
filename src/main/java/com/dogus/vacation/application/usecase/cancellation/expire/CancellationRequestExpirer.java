package com.dogus.vacation.application.usecase.cancellation.expire;

import java.time.LocalDate;

import com.dogus.vacation.domain.exception.ErrorCode;
import com.dogus.vacation.domain.exception.NotFoundException;
import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.domain.model.enums.LeaveRequestStatus;
import com.dogus.vacation.domain.service.LeaveHistoryService;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tek bir iptal talebini, kendi transaction'ında sonuçsuz yapar (T5).
 *
 * <p>Ayrı bir bean'dir: {@link ExpireCancellationRequestsHandler} bu metodu proxy üzerinden
 * çağırır, böylece {@link Propagation#REQUIRES_NEW} gerçekten yeni bir transaction açar
 * (aynı sınıfın içinden {@code this.expire(...)} çağrısında proxy devreye girmezdi). Durum
 * değişikliği ve geçmiş satırı birlikte yazılır ya da birlikte geri alınır (BR-16); bir talebin
 * hatası diğer talepleri etkilemez.
 */
@Component
public class CancellationRequestExpirer {

    private final LeaveRequestRepository leaveRequestRepository;
    private final LeaveHistoryService historyService;

    public CancellationRequestExpirer(LeaveRequestRepository leaveRequestRepository,
                                      LeaveHistoryService historyService) {
        this.leaveRequestRepository = leaveRequestRepository;
        this.historyService = historyService;
    }

    /**
     * @param leaveRequestId talep
     * @param today          gece görevinin "bugün"ü
     * @return talep sonuçsuz yapıldıysa {@code true}; bu arada başka biri karar verdiği için
     *         artık iptal talebinde değilse {@code false}
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public boolean expire(Long leaveRequestId, LocalDate today) {
        LeaveRequest leave = leaveRequestRepository.findById(leaveRequestId)
                .orElseThrow(() -> new NotFoundException(ErrorCode.LEAVE_REQUEST_NOT_FOUND));
        LeaveRequestStatus from = leave.getStatus();
        if (from != LeaveRequestStatus.CANCEL_REQUESTED) {
            return false;
        }
        leave.expireCancellationRequest(today);
        historyService.record(leave, from, null, null);
        return true;
    }
}
