package com.dogus.vacation.application.usecase.cancellation.expire;

import com.dogus.vacation.application.mediator.Request;

/**
 * Başlangıç günü gelen ve karara bağlanmamış iptal taleplerini sonuçsuz yapma isteği
 * (FR-31, BR-18). Endpoint'i yoktur; her gece {@code CancellationExpiryJob} gönderir.
 * Alanı yoktur: "bugün" Handler'da {@code Clock}'tan alınır, işlemi yapan sistemdir.
 */
public record ExpireCancellationRequestsRequest() implements Request<ExpireCancellationRequestsResponse> {
}
