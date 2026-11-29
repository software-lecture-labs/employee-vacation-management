package com.dogus.vacation.application.usecase.leaverequest.detail;

import com.dogus.vacation.application.mediator.Request;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Bir izin talebinin ayrıntısı ve geçmişi (FR-19).
 *
 * @param id talep id'si (yoldan gelir)
 */
public record GetLeaveDetailRequest(
        @NotNull(message = "Talep id'si zorunlu.")
        @Positive(message = "Geçerli bir talep id'si girilmeli.")
        Long id)
        implements Request<GetLeaveDetailResponse> {
}
