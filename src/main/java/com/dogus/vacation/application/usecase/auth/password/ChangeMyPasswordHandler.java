package com.dogus.vacation.application.usecase.auth.password;

import com.dogus.vacation.application.common.CurrentUserProvider;
import com.dogus.vacation.application.mediator.RequestHandler;
import com.dogus.vacation.domain.exception.BusinessException;
import com.dogus.vacation.domain.exception.ErrorCode;
import com.dogus.vacation.domain.model.Employee;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Mevcut şifreyi doğrular ve yeni şifreyi BCrypt hash'i olarak kaydeder (FR-05, FR-02).
 *
 * <p>Pasif çalışan şifre değiştiremez (BR-10). Mevcut şifre yanlışsa 422
 * {@link ErrorCode#WRONG_CURRENT_PASSWORD}; istek geçerli ama kural izin vermiyor. Alınmış
 * token'lar süreleri dolana kadar geçerli kalır (refresh/iptal listesi yok, plan K-8).
 */
@Component
public class ChangeMyPasswordHandler implements RequestHandler<ChangeMyPasswordRequest, ChangeMyPasswordResponse> {

    private static final Logger log = LoggerFactory.getLogger(ChangeMyPasswordHandler.class);

    private final CurrentUserProvider currentUser;
    private final PasswordEncoder passwordEncoder;

    public ChangeMyPasswordHandler(CurrentUserProvider currentUser, PasswordEncoder passwordEncoder) {
        this.currentUser = currentUser;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public ChangeMyPasswordResponse handle(ChangeMyPasswordRequest request) {
        Employee employee = currentUser.currentEmployee();
        if (!employee.isActive()) {
            throw new BusinessException(ErrorCode.INACTIVE_EMPLOYEE);
        }
        if (!passwordEncoder.matches(request.currentPassword(), employee.getPasswordHash())) {
            log.info("Şifre değiştirme reddedildi, mevcut şifre hatalı: çalışan {}", employee.getId());
            throw new BusinessException(ErrorCode.WRONG_CURRENT_PASSWORD);
        }
        employee.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        log.info("Şifre değiştirildi: çalışan {}", employee.getId());
        return new ChangeMyPasswordResponse();
    }
}
