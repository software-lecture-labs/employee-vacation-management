package com.dogus.vacation.application.usecase.auth.password;

import com.dogus.vacation.application.mediator.Request;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Giriş yapan çalışanın kendi şifresini değiştirmesi (FR-05, bonus).
 *
 * <pre>{@code
 * { "currentPassword": "Sifre123!", "newPassword": "YeniSifre456!" }
 * }</pre>
 *
 * @param currentPassword mevcut şifre; doğruluğu Handler'da BCrypt ile kontrol edilir
 * @param newPassword     yeni şifre, 8–72 karakter (çalışan eklemedeki kuralla aynı)
 */
public record ChangeMyPasswordRequest(
        @NotBlank(message = "Mevcut şifre zorunlu.")
        @Size(max = 72, message = "Şifre en fazla 72 karakter olabilir.")
        String currentPassword,

        @NotBlank(message = "Yeni şifre zorunlu.")
        @Size(min = 8, max = 72, message = "Şifre 8–72 karakter olmalı.")
        String newPassword)
        implements Request<ChangeMyPasswordResponse> {

    /** Şifreler loglara düşmesin. */
    @Override
    public String toString() {
        return "ChangeMyPasswordRequest[currentPassword=***, newPassword=***]";
    }
}
