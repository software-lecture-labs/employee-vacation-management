package com.dogus.vacation.application.usecase.leaverequest.approve;

import com.dogus.vacation.application.mediator.Request;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Bekleyen izin talebini onaylama (FR-21, T1). Onaylayan, talebin onaylayıcısı olmalıdır
 * (BR-07); kendi talebini onaylayamaz (FR-24).
 *
 * @param id izin talebi
 */
public record ApproveLeaveRequest(
        @NotNull(message = "İzin talebi belirtilmeli.")
        @Positive(message = "Geçerli bir izin talebi seçilmeli.")
        Long id)
        implements Request<ApproveLeaveResponse> {
}
