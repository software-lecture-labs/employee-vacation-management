package com.dogus.vacation.application.usecase.auth.password;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.dogus.vacation.application.common.CurrentUserProvider;
import com.dogus.vacation.domain.exception.BusinessException;
import com.dogus.vacation.domain.exception.ErrorCode;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.support.TestData;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class ChangeMyPasswordHandlerTest {

    private static final String OLD_HASH = "$2a$10$old-hash";
    private static final String NEW_HASH = "$2a$10$new-hash";

    private PasswordEncoder passwordEncoder;
    private ChangeMyPasswordHandler handler;
    private Employee ayse;

    @BeforeEach
    void setUp() {
        ayse = TestData.employee(TestData.department());
        ayse.setPasswordHash(OLD_HASH);
        CurrentUserProvider currentUser = mock(CurrentUserProvider.class);
        when(currentUser.currentEmployee()).thenReturn(ayse);
        passwordEncoder = mock(PasswordEncoder.class);
        when(passwordEncoder.matches("Sifre123!", OLD_HASH)).thenReturn(true);
        when(passwordEncoder.encode("YeniSifre456!")).thenReturn(NEW_HASH);
        handler = new ChangeMyPasswordHandler(currentUser, passwordEncoder);
    }

    @Test
    void correctCurrentPasswordStoresTheNewHash() {
        handler.handle(new ChangeMyPasswordRequest("Sifre123!", "YeniSifre456!"));

        assertThat(ayse.getPasswordHash()).isEqualTo(NEW_HASH);
    }

    @Test
    void wrongCurrentPasswordIs422AndKeepsTheOldHash() {
        assertThatThrownBy(() -> handler.handle(new ChangeMyPasswordRequest("Yanlis123!", "YeniSifre456!")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.WRONG_CURRENT_PASSWORD);
        assertThat(ayse.getPasswordHash()).isEqualTo(OLD_HASH);
    }

    @Test
    void inactiveEmployeeCannotChangePassword() {
        ayse.setActive(false);

        assertThatThrownBy(() -> handler.handle(new ChangeMyPasswordRequest("Sifre123!", "YeniSifre456!")))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode").isEqualTo(ErrorCode.INACTIVE_EMPLOYEE);
        assertThat(ayse.getPasswordHash()).isEqualTo(OLD_HASH);
    }
}
