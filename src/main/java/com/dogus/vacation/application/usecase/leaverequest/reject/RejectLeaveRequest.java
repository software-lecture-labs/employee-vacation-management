package com.dogus.vacation.application.usecase.leaverequest.reject;

import com.dogus.vacation.application.mediator.Request;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Bekleyen izin talebini gerekçeyle reddetme (FR-22, BR-09). Reddeden, talebin onaylayıcısı
 * olmalıdır (BR-07); kendi talebini reddedemez (FR-24).
 *
 * <p>{@code id} yoldan gelir; Controller gövdeyi {@link #withId(Long)} ile tamamlar.
 *
 * @param id     izin talebi
 * @param reason red gerekçesi; talep sahibine ve geçmişe yazılır; en fazla 500 karakter
 */
public record RejectLeaveRequest(
        @Positive(message = "Geçerli bir izin talebi seçilmeli.")
        Long id,

        @Size(max = 500, message = "Red gerekçesi en fazla 500 karakter olabilir.")
        String reason)
        implements Request<RejectLeaveResponse> {

    /** Gövdeden gelen isteğe yoldaki id'yi ekler; gövdede id olsa bile yoldaki geçerlidir. */
    public RejectLeaveRequest withId(Long pathId) {
        return new RejectLeaveRequest(pathId, reason);
    }
}
