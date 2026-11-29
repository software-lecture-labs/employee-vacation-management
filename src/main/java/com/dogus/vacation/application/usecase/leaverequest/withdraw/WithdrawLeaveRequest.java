package com.dogus.vacation.application.usecase.leaverequest.withdraw;

import com.dogus.vacation.application.mediator.Request;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Talep sahibinin bekleyen talebini geri çekmesi (FR-18). Gövde yoktur; id yoldan gelir.
 *
 * @param id talep id'si
 */
public record WithdrawLeaveRequest(
        @NotNull(message = "Talep id'si zorunlu.")
        @Positive(message = "Geçerli bir talep id'si girilmeli.")
        Long id)
        implements Request<WithdrawLeaveResponse> {
}
