package com.dogus.vacation.application.usecase.auth.password;

import java.util.ArrayList;
import java.util.List;

import com.dogus.vacation.application.mediator.RequestValidator;
import com.dogus.vacation.application.mediator.ValidationError;
import org.springframework.stereotype.Component;

/**
 * {@link ChangeMyPasswordRequest} için alanlar arası kural: yeni şifre mevcut şifreyle aynı
 * olamaz. Mevcut şifrenin doğruluğu veritabanına baktığı için Handler'dadır.
 */
@Component
public class ChangeMyPasswordValidator implements RequestValidator<ChangeMyPasswordRequest> {

    static final String SAME_AS_CURRENT = "Yeni şifre mevcut şifreden farklı olmalı.";

    @Override
    public List<ValidationError> validate(ChangeMyPasswordRequest request) {
        List<ValidationError> errors = new ArrayList<>();
        if (request.newPassword().equals(request.currentPassword())) {
            errors.add(new ValidationError("newPassword", SAME_AS_CURRENT));
        }
        return errors;
    }
}
