package com.dogus.vacation.application.usecase.leaverequest.detail;

import java.util.List;

import com.dogus.vacation.application.mediator.RequestValidator;
import com.dogus.vacation.application.mediator.ValidationError;
import org.springframework.stereotype.Component;

/**
 * {@link GetLeaveDetailRequest} için alanlar arası kural yoktur; id istekteki anotasyonlarla
 * kontrol edilir. Sınıf, her use case'in dört dosyadan oluşması kuralı için vardır.
 */
@Component
public class GetLeaveDetailValidator implements RequestValidator<GetLeaveDetailRequest> {

    @Override
    public List<ValidationError> validate(GetLeaveDetailRequest request) {
        return List.of();
    }
}
