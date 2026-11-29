package com.dogus.vacation.infrastructure.scheduler;

import com.dogus.vacation.application.mediator.Mediator;
import com.dogus.vacation.application.usecase.cancellation.expire.ExpireCancellationRequestsRequest;
import com.dogus.vacation.application.usecase.cancellation.expire.ExpireCancellationRequestsResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Gece görevi (FR-31, T5): her gece 00:05'te (Europe/Istanbul) süresi dolan iptal taleplerini
 * sonuçsuz yapar.
 *
 * <p>İş kuralı içermez; Controller'lar gibi sadece {@code mediator.send(...)} çağırır. Saat
 * {@code app.scheduling.cancellation-expiry-cron} ile değiştirilebilir (sunumda örneğin her
 * dakika: {@code 0 * * * * *}).
 */
@Component
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class CancellationExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(CancellationExpiryJob.class);

    private final Mediator mediator;

    public CancellationExpiryJob(Mediator mediator) {
        this.mediator = mediator;
    }

    @Scheduled(cron = "${app.scheduling.cancellation-expiry-cron:0 5 0 * * *}", zone = "Europe/Istanbul")
    public void expireCancellationRequests() {
        log.info("Gece görevi başladı: süresi dolan iptal talepleri");
        ExpireCancellationRequestsResponse result = mediator.send(new ExpireCancellationRequestsRequest());
        if (!result.failedIds().isEmpty()) {
            log.warn("Gece görevinde hata veren talepler sonraki gece yeniden denenecek: {}", result.failedIds());
        }
    }
}
