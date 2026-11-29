package com.dogus.vacation.application.usecase.cancellation.expire;

import java.util.List;

import com.dogus.vacation.application.mediator.RequestValidator;
import com.dogus.vacation.application.mediator.ValidationError;
import org.springframework.stereotype.Component;

/**
 * {@link ExpireCancellationRequestsRequest} için alanlar arası kurallar.
 *
 * <p>İsteğin alanı yoktur; sınıf, her use case'in dört dosyadan oluşması kuralı (plan 4.2)
 * gereği vardır.
 */
@Component
public class ExpireCancellationRequestsValidator implements RequestValidator<ExpireCancellationRequestsRequest> {

    @Override
    public List<ValidationError> validate(ExpireCancellationRequestsRequest request) {
        return List.of();
    }
}
