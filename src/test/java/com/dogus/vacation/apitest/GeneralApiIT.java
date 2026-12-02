package com.dogus.vacation.apitest;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.dogus.vacation.apitest.support.ApiRequest;
import com.dogus.vacation.apitest.support.Category;
import com.dogus.vacation.apitest.support.ApiResponse;
import com.dogus.vacation.apitest.support.ApiTestSettings;
import com.dogus.vacation.apitest.support.QaData;
import com.dogus.vacation.apitest.support.QaIds;
import com.dogus.vacation.apitest.support.QaUser;
import com.dogus.vacation.apitest.support.Scenario;
import com.dogus.vacation.apitest.support.SoftChecks;

/** Uygulama geneli kurallar ({@code API_TEST_ANALYSIS.md} §9.9). */
class GeneralApiIT extends ApiTestBase {

    private static final Set<String> ERROR_FIELDS = Set.of("timestamp", "status", "code", "message", "path", "fieldErrors");

    @Test
    @Scenario(id = "GEN-01", category = Category.GENERAL, rule = "NFR-05",
            name = "Bütün hatalar aynı JSON biçimindedir (NFR-05)",
            purpose = "400, 401, 403, 404 ve 409 cevaplarının aynı altı alanı taşıdığını ve stack trace içermediğini doğrulamak.",
            preconditions = "Yıllık QA fikstürü Çalışan A ve QA İK. Hatalar veri oluşturmayan isteklerle üretilir "
                    + "(boş talep gövdesi, token'sız istek, yetkisiz adres, olmayan id, kayıtlı QA departman adı).",
            endpoint = "Çoklu: hata cevapları",
            expected = "Her cevapta yalnızca timestamp, status, code, message, path, fieldErrors; status = HTTP kodu; "
                    + "trace/exception alanı yok; 400'de fieldErrors dolu")
    void everyErrorHasTheSameShape() {
        QaUser employee = QaData.memberA();
        QaUser hr = QaData.operator();
        QaData.departmentId();

        Map<String, Supplier<ApiResponse>> errors = new LinkedHashMap<>();
        errors.put("400 doğrulama", () -> ApiRequest.post("/api/leave-requests").as(employee).json(Map.of())
                .step("400: boş talep gövdesi").expect(400).send().expectErrorCode("VALIDATION_FAILED"));
        errors.put("401 token yok", () -> ApiRequest.get("/api/leave-balances/mine")
                .step("401: token'sız istek").expect(401).send().expectErrorCode("AUTHENTICATION_REQUIRED"));
        errors.put("403 rol", () -> ApiRequest.get("/api/employees").as(employee)
                .step("403: çalışan, İK adresini çağırır").expect(403).send().expectErrorCode("ACTION_NOT_ALLOWED"));
        errors.put("404 kayıt yok", () -> ApiRequest.get("/api/leave-requests/" + QaIds.MISSING_ID).as(employee)
                .step("404: olmayan talep").expect(404).send().expectErrorCode("LEAVE_REQUEST_NOT_FOUND"));
        errors.put("409 tekillik", () -> ApiRequest.post("/api/departments").as(hr)
                .json(Map.of("name", ApiTestSettings.QA_DEPARTMENT))
                .step("409: kayıtlı QA departman adı").expect(409).send().expectErrorCode("DUPLICATE_VALUE"));

        SoftChecks soft = new SoftChecks();
        errors.forEach((label, call) -> soft.check(label, () -> {
            ApiResponse res = call.get();
            Set<String> keys = res.json().getMap("$").keySet().stream().map(String::valueOf)
                    .collect(Collectors.toSet());
            res.expectThat("Alanlar tam olarak ortak biçim", ERROR_FIELDS, keys, keys.equals(ERROR_FIELDS))
                    .expectField("status", res.status())
                    .expectPresent("timestamp")
                    .expectPresent("message")
                    .expectThat("Cevapta stack trace yok", "yok", res.body().contains("Exception") ? "var" : "yok",
                            !res.body().contains("Exception") && !res.body().contains("\tat "));
            if (res.status() == 400) {
                res.expectPresent("fieldErrors[0].field");
            }
        }));
        soft.assertAll();
    }
}
