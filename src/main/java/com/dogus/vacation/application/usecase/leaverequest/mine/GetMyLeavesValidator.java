package com.dogus.vacation.application.usecase.leaverequest.mine;

import java.util.List;

import com.dogus.vacation.application.mediator.RequestValidator;
import com.dogus.vacation.application.mediator.ValidationError;
import org.springframework.stereotype.Component;

/**
 * {@link GetMyLeavesRequest} için alanlar arası kural yoktur; sayfa sınırları istekteki
 * anotasyonlarla kontrol edilir. Sınıf, her use case'in dört dosyadan oluşması kuralı için vardır.
 */
@Component
public class GetMyLeavesValidator implements RequestValidator<GetMyLeavesRequest> {

    @Override
    public List<ValidationError> validate(GetMyLeavesRequest request) {
        return List.of();
    }
}
