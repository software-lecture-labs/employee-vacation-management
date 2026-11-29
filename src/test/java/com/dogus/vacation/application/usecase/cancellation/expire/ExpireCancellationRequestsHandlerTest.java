package com.dogus.vacation.application.usecase.cancellation.expire;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import com.dogus.vacation.domain.exception.InvalidStateTransitionException;
import com.dogus.vacation.domain.model.enums.LeaveRequestStatus;
import com.dogus.vacation.infrastructure.persistence.LeaveRequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Gece görevinin döngü kuralları (T5): bir talepteki hata diğerlerini durdurmaz, sonuçlar
 * ayrı ayrı raporlanır. Veritabanı yok; transaction davranışı entegrasyon testinde.
 */
class ExpireCancellationRequestsHandlerTest {

    private static final ZoneId ISTANBUL = ZoneId.of("Europe/Istanbul");
    /** 2026-11-30 00:05 İstanbul. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-11-29T21:05:00Z"), ISTANBUL);
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 30);

    private LeaveRequestRepository repository;
    private CancellationRequestExpirer expirer;
    private ExpireCancellationRequestsHandler handler;

    @BeforeEach
    void setUp() {
        repository = mock(LeaveRequestRepository.class);
        expirer = mock(CancellationRequestExpirer.class);
        handler = new ExpireCancellationRequestsHandler(repository, expirer, CLOCK);
    }

    @Test
    void usesTodayInIstanbulToFindRequests() {
        when(repository.findIdsByStatusStartingOnOrBefore(LeaveRequestStatus.CANCEL_REQUESTED, TODAY))
                .thenReturn(List.of());

        ExpireCancellationRequestsResponse response = handler.handle(new ExpireCancellationRequestsRequest());

        assertThat(response.runDate()).isEqualTo(TODAY);
        assertThat(response.expiredIds()).isEmpty();
    }

    @Test
    void failureInOneRequestDoesNotStopTheOthers() {
        when(repository.findIdsByStatusStartingOnOrBefore(LeaveRequestStatus.CANCEL_REQUESTED, TODAY))
                .thenReturn(List.of(1L, 2L, 3L, 4L));
        when(expirer.expire(1L, TODAY)).thenReturn(true);
        when(expirer.expire(2L, TODAY)).thenThrow(new InvalidStateTransitionException("bozuk kayıt"));
        when(expirer.expire(3L, TODAY)).thenReturn(false);
        when(expirer.expire(4L, TODAY)).thenReturn(true);

        ExpireCancellationRequestsResponse response = handler.handle(new ExpireCancellationRequestsRequest());

        assertThat(response.expiredIds()).containsExactly(1L, 4L);
        assertThat(response.skippedIds()).containsExactly(3L);
        assertThat(response.failedIds()).containsExactly(2L);
        verify(expirer).expire(4L, TODAY);
    }
}
