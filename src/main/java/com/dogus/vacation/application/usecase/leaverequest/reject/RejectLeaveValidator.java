package com.dogus.vacation.application.usecase.leaverequest.reject;

import java.util.ArrayList;
import java.util.List;

import com.dogus.vacation.application.mediator.RequestValidator;
import com.dogus.vacation.application.mediator.ValidationError;
import org.springframework.stereotype.Component;

/**
 * {@link RejectLeaveRequest} kuralları: talep seçilmiş olmalı ve gerekçe boş olmamalı (BR-09).
 * Sadece boşluktan oluşan gerekçe de boş sayılır. Yetki ve durum Handler'dadır.
 */
@Component
public class RejectLeaveValidator implements RequestValidator<RejectLeaveRequest> {

    @Override
    public List<ValidationError> validate(RejectLeaveRequest request) {
        List<ValidationError> errors = new ArrayList<>();
        if (request.id() == null) {
            errors.add(new ValidationError("id", "İzin talebi belirtilmeli."));
        }
        if (request.reason() == null || request.reason().isBlank()) {
            errors.add(new ValidationError("reason", "Red gerekçesi zorunlu."));
        }
        return errors;
    }
}
