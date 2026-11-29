package com.dogus.vacation.application.usecase.leaverequest.approve;

import java.util.List;

import com.dogus.vacation.application.mediator.RequestValidator;
import com.dogus.vacation.application.mediator.ValidationError;
import org.springframework.stereotype.Component;

/**
 * {@link ApproveLeaveRequest} için alanlar arası kural yoktur. Yetki, durum ve bakiye veritabanına
 * baktığı için Handler'dadır.
 */
@Component
public class ApproveLeaveValidator implements RequestValidator<ApproveLeaveRequest> {

    @Override
    public List<ValidationError> validate(ApproveLeaveRequest request) {
        return List.of();
    }
}
