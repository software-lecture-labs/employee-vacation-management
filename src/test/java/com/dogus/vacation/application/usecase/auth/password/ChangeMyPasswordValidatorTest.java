package com.dogus.vacation.application.usecase.auth.password;

import static org.assertj.core.api.Assertions.assertThat;

import com.dogus.vacation.application.mediator.ValidationError;
import org.junit.jupiter.api.Test;

class ChangeMyPasswordValidatorTest {

    private final ChangeMyPasswordValidator validator = new ChangeMyPasswordValidator();

    @Test
    void newPasswordMustDifferFromCurrent() {
        assertThat(validator.validate(new ChangeMyPasswordRequest("Sifre123!", "Sifre123!")))
                .containsExactly(new ValidationError("newPassword", ChangeMyPasswordValidator.SAME_AS_CURRENT));
    }

    @Test
    void differentPasswordIsValid() {
        assertThat(validator.validate(new ChangeMyPasswordRequest("Sifre123!", "YeniSifre456!"))).isEmpty();
    }

    @Test
    void passwordsAreNotPrintedInLogs() {
        assertThat(new ChangeMyPasswordRequest("Sifre123!", "YeniSifre456!").toString())
                .doesNotContain("Sifre123!")
                .doesNotContain("YeniSifre456!");
    }
}
