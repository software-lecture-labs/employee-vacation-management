package com.dogus.vacation.infrastructure.scheduler;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.time.LocalDate;
import java.util.List;

import com.dogus.vacation.application.mediator.Mediator;
import com.dogus.vacation.application.usecase.cancellation.expire.ExpireCancellationRequestsRequest;
import com.dogus.vacation.application.usecase.cancellation.expire.ExpireCancellationRequestsResponse;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.annotation.Scheduled;

class CancellationExpiryJobTest {

    @Test
    void sendsTheExpiryRequestThroughTheMediator() {
        Mediator mediator = mock(Mediator.class);
        when(mediator.send(any(ExpireCancellationRequestsRequest.class))).thenReturn(
                new ExpireCancellationRequestsResponse(LocalDate.of(2026, 11, 30), List.of(1L), List.of(), List.of(2L)));

        new CancellationExpiryJob(mediator).expireCancellationRequests();

        verify(mediator).send(any(ExpireCancellationRequestsRequest.class));
    }

    @Test
    void runsEveryNightAtFivePastMidnightIstanbulTime() throws NoSuchMethodException {
        Method job = CancellationExpiryJob.class.getMethod("expireCancellationRequests");
        Scheduled scheduled = job.getAnnotation(Scheduled.class);

        Assertions.assertThat(scheduled.cron()).isEqualTo("${app.scheduling.cancellation-expiry-cron:0 5 0 * * *}");
        Assertions.assertThat(scheduled.zone()).isEqualTo("Europe/Istanbul");
    }
}
