package com.dogus.vacation.application.usecase.cancellation.expire;

import java.time.LocalDate;
import java.util.List;

/**
 * Gece görevinin sonucu; loga yazılır.
 *
 * @param runDate    görevin "bugün" kabul ettiği tarih
 * @param expiredIds sonuçsuz yapılan taleplerin id'leri
 * @param skippedIds bu arada başka biri karar verdiği için atlanan taleplerin id'leri
 * @param failedIds  hata verip kendi transaction'ı geri alınan taleplerin id'leri (sonraki gece
 *                   yeniden denenir)
 */
public record ExpireCancellationRequestsResponse(
        LocalDate runDate,
        List<Long> expiredIds,
        List<Long> skippedIds,
        List<Long> failedIds) {

    public ExpireCancellationRequestsResponse {
        expiredIds = List.copyOf(expiredIds);
        skippedIds = List.copyOf(skippedIds);
        failedIds = List.copyOf(failedIds);
    }
}
