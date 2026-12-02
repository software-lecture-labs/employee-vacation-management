package com.dogus.vacation.apitest;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;

import com.dogus.vacation.apitest.support.ApiRequest;
import com.dogus.vacation.apitest.support.Category;
import com.dogus.vacation.apitest.support.Dates;
import com.dogus.vacation.apitest.support.QaData;
import com.dogus.vacation.apitest.support.QaIds;
import com.dogus.vacation.apitest.support.QaUser;
import com.dogus.vacation.apitest.support.Scenario;
import com.dogus.vacation.apitest.support.SoftChecks;

/**
 * Rol yetkisi (403) senaryoları ({@code API_TEST_ANALYSIS.md} §9.2).
 *
 * <p><b>Güvenlik tasarımı:</b> {@code @PreAuthorize} controller metodu çalışmadan önce değerlendirilir
 * ({@code SecurityConfig} {@code @EnableMethodSecurity}); reddedilen istek Validator'a, Handler'a ve veritabanına
 * ulaşmaz. Buna ek olarak, yetki kontrolü bozuk çıksa bile ekip verisi etkilenmesin diye istekler zararsız
 * hedeflerle gönderilir: olmayan id ({@value #MISSING_ID}), olmayan departman, geçersiz yıl (1900), geçersiz
 * izin türü kodu. Yetki bozuksa cevap 403 yerine 400/404 olur ve senaryo FAIL raporlanır. Gövdeler geçerli
 * JSON'dur: Spring gövdeyi yetki kontrolünden önce çözdüğü için bozuk gövde 400 verirdi.
 */
class RoleAuthorizationApiIT extends ApiTestBase {

    static final long MISSING_ID = QaIds.MISSING_ID;

    @Test
    @Scenario(id = "ROLE-01", category = Category.AUTHORIZATION, rule = "FR-03",
            name = "EMPLOYEE, İK'ya özel adreslere erişemez",
            purpose = "Çalışan rolünün İK'ya özel 12 işlemde 403 ve ortak hata biçimi aldığını doğrulamak.",
            preconditions = "Yıllık QA fikstürü Çalışan A. İstekler zararsız hedeflerle gönderilir (sınıf açıklaması); veri oluşturulmaz.",
            endpoint = "Çoklu: İK'ya özel adresler",
            expected = "Her istek 403; code=ACTION_NOT_ALLOWED")
    void employeeCannotUseHrEndpoints() {
        hrOnlyProbes(QaData.memberA());
    }

    @Test
    @Scenario(id = "ROLE-02", category = Category.AUTHORIZATION, rule = "FR-03",
            name = "EMPLOYEE, yönetici/İK karar adreslerine erişemez",
            purpose = "Çalışan rolünün onay, red, iptal, bekleyenler ve başkasının bakiyesi adreslerinde 403 aldığını doğrulamak.",
            preconditions = "Yıllık QA fikstürü Çalışan A. Karar adreslerine olmayan talep id'si gönderilir; veri oluşturulmaz.",
            endpoint = "Çoklu: MANAGER/HR karar adresleri",
            expected = "Her istek 403; code=ACTION_NOT_ALLOWED")
    void employeeCannotUseDecisionEndpoints() {
        QaUser employee = QaData.memberA();
        String leave = "/api/leave-requests/" + MISSING_ID;
        Map<String, Supplier<ApiRequest>> probes = new LinkedHashMap<>();
        probes.put("GET /api/leave-requests/pending", () -> ApiRequest.get("/api/leave-requests/pending"));
        probes.put("POST /api/leave-requests/{id}/approve", () -> ApiRequest.post(leave + "/approve"));
        probes.put("POST /api/leave-requests/{id}/reject",
                () -> ApiRequest.post(leave + "/reject").json(Map.of("reason", QaData.prefix() + " yetki testi")));
        probes.put("POST /api/leave-requests/{id}/cancel",
                () -> ApiRequest.post(leave + "/cancel").json(Map.of("reason", QaData.prefix() + " yetki testi")));
        probes.put("POST /api/leave-requests/{id}/cancel-request/approve",
                () -> ApiRequest.post(leave + "/cancel-request/approve"));
        probes.put("POST /api/leave-requests/{id}/cancel-request/reject",
                () -> ApiRequest.post(leave + "/cancel-request/reject"));
        probes.put("GET /api/employees/{id}/leave-balances",
                () -> ApiRequest.get("/api/employees/" + MISSING_ID + "/leave-balances"));
        expectForbidden(employee, probes);
    }

    @Test
    @Scenario(id = "ROLE-03", category = Category.AUTHORIZATION, rule = "FR-03",
            name = "MANAGER, İK'ya özel adreslere erişemez",
            purpose = "Yönetici rolünün İK'ya özel 12 işlemde 403 aldığını doğrulamak.",
            preconditions = "Yıllık QA fikstürü Yönetici A. İstekler zararsız hedeflerle gönderilir; veri oluşturulmaz.",
            endpoint = "Çoklu: İK'ya özel adresler",
            expected = "Her istek 403; code=ACTION_NOT_ALLOWED")
    void managerCannotUseHrEndpoints() {
        hrOnlyProbes(QaData.managerA());
    }

    /** İK'ya özel 12 işlem (analizdeki envanter #5–11, 14, 15, 17, 18, 31). */
    private static void hrOnlyProbes(QaUser caller) {
        Map<String, Object> employeeBody = new LinkedHashMap<>();
        employeeBody.put("firstName", QaData.prefix());
        employeeBody.put("lastName", "Yetki Testi");
        employeeBody.put("email", "qa." + System.nanoTime() + ".yetki" + QaData.EMAIL_DOMAIN);
        employeeBody.put("password", QaData.newPassword());
        employeeBody.put("hireDate", Dates.today().minusYears(2).toString());
        employeeBody.put("birthDate", "1995-01-10");
        employeeBody.put("role", "EMPLOYEE");
        employeeBody.put("departmentId", MISSING_ID);
        Map<String, Object> updateBody = new LinkedHashMap<>(employeeBody);
        updateBody.remove("password");

        Map<String, Supplier<ApiRequest>> probes = new LinkedHashMap<>();
        probes.put("POST /api/departments", () -> ApiRequest.post("/api/departments").json(Map.of("name", "")));
        probes.put("PUT /api/departments/{id}",
                () -> ApiRequest.put("/api/departments/" + MISSING_ID).json(Map.of("name", QaData.prefix() + " Yetki")));
        probes.put("GET /api/employees", () -> ApiRequest.get("/api/employees"));
        probes.put("POST /api/employees", () -> ApiRequest.post("/api/employees").json(employeeBody));
        probes.put("GET /api/employees/{id}", () -> ApiRequest.get("/api/employees/" + MISSING_ID));
        probes.put("PUT /api/employees/{id}", () -> ApiRequest.put("/api/employees/" + MISSING_ID).json(updateBody));
        probes.put("POST /api/employees/{id}/deactivate",
                () -> ApiRequest.post("/api/employees/" + MISSING_ID + "/deactivate"));
        probes.put("POST /api/leave-balances/accruals",
                () -> ApiRequest.post("/api/leave-balances/accruals").query("year", 1900));
        probes.put("POST /api/leave-balances/carry-overs",
                () -> ApiRequest.post("/api/leave-balances/carry-overs").query("fromYear", 1900));
        probes.put("POST /api/leave-types", () -> ApiRequest.post("/api/leave-types")
                .json(Map.of("code", "x", "name", QaData.prefix() + " Yetki", "deductsFromBalance", false)));
        probes.put("PUT /api/leave-types/{id}", () -> ApiRequest.put("/api/leave-types/" + MISSING_ID)
                .json(Map.of("name", QaData.prefix() + " Yetki", "active", true)));
        probes.put("GET /api/leave-requests/history", () -> ApiRequest.get("/api/leave-requests/history"));
        expectForbidden(caller, probes);
    }

    private static void expectForbidden(QaUser caller, Map<String, Supplier<ApiRequest>> probes) {
        String token = caller.token();
        SoftChecks soft = new SoftChecks();
        List.copyOf(probes.entrySet()).forEach(probe -> soft.check(probe.getKey(), () ->
                probe.getValue().get().as(token)
                        .step(caller.role() + " → " + probe.getKey())
                        .expect(403).send()
                        .expectErrorCode("ACTION_NOT_ALLOWED")));
        soft.assertAll();
    }
}
