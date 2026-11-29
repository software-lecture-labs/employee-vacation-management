package com.dogus.vacation.application.usecase.cancellation.expire;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.dogus.vacation.application.mediator.RequestHandler;
import com.dogus.vacation.domain.model.enums.LeaveRequestStatus;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Başlangıç günü gelmiş ve hâlâ karara bağlanmamış iptal taleplerini sonuçsuz yapar
 * (FR-31, BR-18; T5). İzin onaylı olarak kullanılır, gün iade edilmez.
 *
 * <p><b>Bilerek tek transaction kullanmaz.</b> Talepler önce okunur, sonra her biri
 * {@link CancellationRequestExpirer} ile kendi transaction'ında işlenir. Bir talep hata verirse
 * yalnızca onun transaction'ı geri alınır, hata loglanır ve sıradaki talebe geçilir; o talep
 * iptal talebinde kalır ve sonraki gece yeniden denenir. Hatanın yakalanması rollback'i
 * engellemez: yakalandığı yerde talebin transaction'ı zaten kapanmıştır.
 *
 * <p>Görev iki kez çalışsa da aynı talebi iki kez işlemez: sonuçsuz olan talep artık
 * iptal talebinde değildir.
 */
@Component
public class ExpireCancellationRequestsHandler
        implements RequestHandler<ExpireCancellationRequestsRequest, ExpireCancellationRequestsResponse> {

    private static final Logger log = LoggerFactory.getLogger(ExpireCancellationRequestsHandler.class);

    private final LeaveRequestRepository leaveRequestRepository;
    private final CancellationRequestExpirer expirer;
    private final Clock clock;

    public ExpireCancellationRequestsHandler(LeaveRequestRepository leaveRequestRepository,
                                             CancellationRequestExpirer expirer, Clock clock) {
        this.leaveRequestRepository = leaveRequestRepository;
        this.expirer = expirer;
        this.clock = clock;
    }

    @Override
    public ExpireCancellationRequestsResponse handle(ExpireCancellationRequestsRequest request) {
        LocalDate today = LocalDate.now(clock);
        List<Long> candidates = leaveRequestRepository.findIdsByStatusStartingOnOrBefore(
                LeaveRequestStatus.CANCEL_REQUESTED, today);

        List<Long> expired = new ArrayList<>();
        List<Long> skipped = new ArrayList<>();
        List<Long> failed = new ArrayList<>();
        for (Long id : candidates) {
            try {
                if (expirer.expire(id, today)) {
                    expired.add(id);
                } else {
                    skipped.add(id);
                }
            } catch (RuntimeException ex) {
                failed.add(id);
                log.error("İptal talebi sonuçsuz yapılamadı, transaction'ı geri alındı: talep={}", id, ex);
            }
        }

        log.info("Gece görevi ({}): {} iptal talebi sonuçsuz, {} atlandı, {} hata",
                today, expired.size(), skipped.size(), failed.size());
        return new ExpireCancellationRequestsResponse(today, expired, skipped, failed);
    }
}
