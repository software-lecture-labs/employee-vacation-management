package com.dogus.vacation.application.usecase.leaverequest.pending;

import java.util.List;

import com.dogus.vacation.application.mediator.RequestValidator;
import com.dogus.vacation.application.mediator.ValidationError;
import org.springframework.stereotype.Component;

/**
 * {@link GetPendingApprovalsRequest} için alanlar arası kural yoktur; sayfa sınırları istekteki
 * anotasyonlarla kontrol edilir. Sınıf, her use case'in dört dosyadan oluşması kuralı için vardır.
 */
@Component
public class GetPendingApprovalsValidator implements RequestValidator<GetPendingApprovalsRequest> {

    @Override
    public List<ValidationError> validate(GetPendingApprovalsRequest request) {
        return List.of();
    }
}
