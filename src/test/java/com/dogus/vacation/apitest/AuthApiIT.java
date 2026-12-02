package com.dogus.vacation.apitest;

import java.util.Map;

import org.junit.jupiter.api.Test;

import com.dogus.vacation.apitest.support.ApiRequest;
import com.dogus.vacation.apitest.support.Category;
import com.dogus.vacation.apitest.support.ApiResponse;
import com.dogus.vacation.apitest.support.QaData;
import com.dogus.vacation.apitest.support.QaUser;
import com.dogus.vacation.apitest.support.RequiresApproval;
import com.dogus.vacation.apitest.support.Scenario;

/** Kimlik doğrulama ve profil senaryoları ({@code API_TEST_ANALYSIS.md} §9.1). */
class AuthApiIT extends ApiTestBase {

    private static final String LOGIN = "/api/auth/login";

    @Test
    @Scenario(id = "AUTH-01", category = Category.AUTHENTICATION, rule = "FR-01, FR-02, FR-04",
            name = "Geçerli e-posta ve şifreyle giriş",
            purpose = "Aktif bir çalışanın doğru bilgilerle token alabildiğini ve cevabın şifre içermediğini doğrulamak.",
            preconditions = "Yıllık QA fikstürü: Çalışan A (EMPLOYEE, aktif). Yoksa QA İK bir kez oluşturur.",
            endpoint = "POST /api/auth/login",
            expected = "200; tokenType=Bearer; accessToken ve expiresAt dolu; employee.email = giriş e-postası; "
                    + "cevapta password alanı yok")
    void validCredentialsReturnAToken() {
        QaUser employee = QaData.memberA();

        ApiResponse res = ApiRequest.post(LOGIN)
                .json(Map.of("email", employee.email(), "password", employee.password()))
                .step("Geçerli bilgilerle giriş")
                .expect(200)
                .send();

        res.expectField("tokenType", "Bearer")
                .expectPresent("accessToken")
                .expectPresent("expiresAt")
                .expectField("employee.id", employee.id())
                .expectField("employee.email", employee.email())
                .expectField("employee.role", "EMPLOYEE")
                .expectAbsent("employee.password")
                .expectAbsent("employee.passwordHash");
    }

    @Test
    @Scenario(id = "AUTH-03", category = Category.AUTHENTICATION, rule = "FR-01 (hatalı girişte aynı cevap: LoginHandler)",
            name = "Yanlış şifre ve kayıtlı olmayan e-posta aynı cevabı alır",
            purpose = "Hatalı girişlerin 401 döndüğünü ve cevaptan e-postanın kayıtlı olup olmadığının anlaşılamadığını doğrulamak.",
            preconditions = "Yıllık QA fikstürü Çalışan A; kayıtlı olmayan, koşuya özel bir e-posta. Veri oluşturulmaz.",
            endpoint = "POST /api/auth/login",
            expected = "Her iki istek 401; code=INVALID_CREDENTIALS; message alanları aynı")
    void wrongPasswordAndUnknownEmailLookTheSame() {
        QaUser employee = QaData.memberA();

        ApiResponse wrongPassword = ApiRequest.post(LOGIN)
                .json(Map.of("email", employee.email(), "password", QaData.newPassword()))
                .step("Kayıtlı e-posta, yanlış şifre").expect(401).send()
                .expectErrorCode("INVALID_CREDENTIALS");
        ApiResponse unknownEmail = ApiRequest.post(LOGIN)
                .json(Map.of("email", "qa.yok." + System.nanoTime() + QaData.EMAIL_DOMAIN, "password", QaData.newPassword()))
                .step("Kayıtlı olmayan e-posta").expect(401).send()
                .expectErrorCode("INVALID_CREDENTIALS");

        String first = wrongPassword.json().getString("message");
        String second = unknownEmail.json().getString("message");
        unknownEmail.expectThat("İki cevabın mesajı aynı", first, second, first != null && first.equals(second));
    }

    @Test
    @RequiresApproval(property = "api.allow.deactivateQaUsers",
            reason = "Bir QA test kullanıcısının pasife alınmasını gerektiriyor; API'de geri aktif etme yolu yok.")
    @Scenario(id = "AUTH-04", category = Category.AUTHENTICATION, rule = "BR-10",
            name = "Pasif çalışan doğru şifreyle de giriş yapamaz",
            purpose = "BR-10: pasife alınan çalışanın token alamadığını doğrulamak.",
            preconditions = "Yıllık QA fikstürü 'Pasif Çalışan'. Hâlâ aktifse QA İK tarafından pasife alınır (yalnızca bu QA "
                    + "hesabı; sonraki koşularda pasif hâliyle yeniden kullanılır).",
            endpoint = "POST /api/auth/login",
            expected = "401; code=INVALID_CREDENTIALS")
    void inactiveEmployeeCannotSignIn() {
        QaUser employee = QaData.inactiveFixture();
        ApiRequest.post("/api/employees/" + employee.id() + "/deactivate").as(QaData.operator())
                .step("Hazırlık: QA fikstürünün pasif olduğu sağlanır (idempotent)").setup().expect(200).send();

        ApiRequest.post(LOGIN)
                .json(Map.of("email", employee.email(), "password", employee.password()))
                .step("Pasif çalışan doğru şifreyle giriş dener").expect(401).send()
                .expectErrorCode("INVALID_CREDENTIALS");
    }

    @Test
    @Scenario(id = "AUTH-07", category = Category.AUTHENTICATION, rule = "FR-03, NFR-05",
            name = "Token'sız istek korumalı adrese ulaşamaz",
            purpose = "Token olmadan korumalı bir adresin 401 ve ortak hata biçimiyle reddedildiğini doğrulamak.",
            preconditions = "Yok (token gönderilmez, veri oluşturulmaz).",
            endpoint = "GET /api/me",
            expected = "401; code=AUTHENTICATION_REQUIRED; WWW-Authenticate: Bearer")
    void requestWithoutTokenIsRejected() {
        ApiRequest.get("/api/me")
                .step("Token'sız profil isteği")
                .expect(401)
                .send()
                .expectErrorCode("AUTHENTICATION_REQUIRED")
                .expectField("status", 401)
                .expectField("path", "/api/me")
                .expectHeader("WWW-Authenticate", "Bearer");
    }

    @Test
    @Scenario(id = "AUTH-08", category = Category.AUTHENTICATION, rule = "FR-11",
            name = "Kendi profilini görme",
            purpose = "GET /api/me'nin token sahibinin bilgilerini, departmanını ve yöneticisini döndüğünü doğrulamak.",
            preconditions = "Yıllık QA fikstürleri: Yönetici A ve ona bağlı Çalışan A. Veri oluşturulmaz.",
            endpoint = "GET /api/me",
            expected = "200; employee.id/email token sahibininki; manager.id = yöneticinin id'si; departmentName dolu; şifre yok")
    void profileShowsTheSignedInEmployee() {
        QaUser member = QaData.memberA();

        ApiRequest.get("/api/me").as(member)
                .step("Çalışan kendi profilini ister").expect(200).send()
                .expectField("employee.id", member.id())
                .expectField("employee.email", member.email())
                .expectField("employee.manager.id", QaData.managerA().id())
                .expectPresent("employee.departmentName")
                .expectField("employee.active", true)
                .expectAbsent("employee.password");
    }

    @Test
    @Scenario(id = "AUTH-09", category = Category.AUTHENTICATION, rule = "FR-05",
            name = "Kendi şifresini değiştirme",
            purpose = "Şifre değişikliğinden sonra eski şifrenin geçersiz, yeni şifrenin geçerli olduğunu doğrulamak.",
            preconditions = "Yıllık QA fikstürü 'Yeni Başlayan'. Şifresi geçici bir değere çevrilir ve test sonunda aynı API "
                    + "ile eski değerine geri alınır (yeni hesap açılmaz).",
            endpoint = "PUT /api/me/password",
            expected = "204 (gövde yok); eski şifreyle giriş 401 INVALID_CREDENTIALS; yeni şifreyle giriş 200; "
                    + "sonunda şifre geri alınır (204)")
    void changingThePasswordReplacesTheOldOne() {
        QaUser employee = QaData.newcomer();
        String newPassword = QaData.newPassword();

        ApiResponse change = ApiRequest.put("/api/me/password").as(employee)
                .json(Map.of("currentPassword", employee.password(), "newPassword", newPassword))
                .step("Şifre değiştirilir").expect(204).send();
        try {
            change.expectThat("Cevap gövdesi boş", "boş", change.body().isEmpty() ? "boş" : change.body(),
                    change.body().isEmpty());
            ApiRequest.post(LOGIN)
                    .json(Map.of("email", employee.email(), "password", employee.password()))
                    .step("Eski şifreyle giriş").expect(401).send()
                    .expectErrorCode("INVALID_CREDENTIALS");
            ApiRequest.post(LOGIN)
                    .json(Map.of("email", employee.email(), "password", newPassword))
                    .step("Yeni şifreyle giriş").expect(200).send()
                    .expectPresent("accessToken");
        } finally {
            ApiRequest.put("/api/me/password").as(employee)
                    .json(Map.of("currentPassword", newPassword, "newPassword", employee.password()))
                    .step("Temizlik: fikstürün şifresi eski değerine geri alınır").expect(204).send();
        }
    }
}
