package com.dogus.vacation.application.usecase.leaverequest.withdraw;

import java.util.List;

import com.dogus.vacation.application.mediator.RequestValidator;
import com.dogus.vacation.application.mediator.ValidationError;
import org.springframework.stereotype.Component;

/**
 * {@link WithdrawLeaveRequest} için alanlar arası kural yoktur; id istekteki anotasyonlarla
 * kontrol edilir. Sınıf, her use case'in dört dosyadan oluşması kuralı için vardır.
 */
@Component
public class WithdrawLeaveValidator implements RequestValidator<WithdrawLeaveRequest> {

    @Override
    public List<ValidationError> validate(WithdrawLeaveRequest request) {
        return List.of();
    }
}
