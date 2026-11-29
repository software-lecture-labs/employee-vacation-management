package com.dogus.vacation.application.usecase.leaverequest.mine;

import com.dogus.vacation.application.mediator.Request;
import com.dogus.vacation.domain.model.enums.LeaveRequestStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Giriş yapan çalışanın kendi izin talepleri (FR-19). Sayfa verilmezse ilk sayfa, büyüklük
 * verilmezse 20 kayıt (NFR-07).
 *
 * @param status sadece bu durumdakiler; boşsa hepsi
 * @param page   sayfa numarası (0'dan başlar)
 * @param size   sayfa büyüklüğü (1–100)
 */
public record GetMyLeavesRequest(
        LeaveRequestStatus status,

        @Min(value = 0, message = "Sayfa numarası negatif olamaz.")
        Integer page,

        @Min(value = 1, message = "Sayfa büyüklüğü en az 1 olmalı.")
        @Max(value = 100, message = "Sayfa büyüklüğü en fazla 100 olabilir.")
        Integer size)
        implements Request<GetMyLeavesResponse> {

    /** Varsayılan sayfa büyüklüğü (NFR-07). */
    public static final int DEFAULT_SIZE = 20;

    public GetMyLeavesRequest {
        page = (page == null) ? 0 : page;
        size = (size == null) ? DEFAULT_SIZE : size;
    }
}
