package com.dogus.vacation.application.usecase.leaverequest.pending;

import com.dogus.vacation.application.mediator.Request;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Giriş yapan yönetici veya İK'nın karar vermesi gereken talepler (FR-20). Sayfa verilmezse
 * ilk sayfa, büyüklük verilmezse 20 kayıt (NFR-07).
 *
 * @param page sayfa numarası (0'dan başlar)
 * @param size sayfa büyüklüğü (1–100)
 */
public record GetPendingApprovalsRequest(
        @Min(value = 0, message = "Sayfa numarası negatif olamaz.")
        Integer page,

        @Min(value = 1, message = "Sayfa büyüklüğü en az 1 olmalı.")
        @Max(value = 100, message = "Sayfa büyüklüğü en fazla 100 olabilir.")
        Integer size)
        implements Request<GetPendingApprovalsResponse> {

    /** Varsayılan sayfa büyüklüğü (NFR-07). */
    public static final int DEFAULT_SIZE = 20;

    public GetPendingApprovalsRequest {
        page = (page == null) ? 0 : page;
        size = (size == null) ? DEFAULT_SIZE : size;
    }
}
