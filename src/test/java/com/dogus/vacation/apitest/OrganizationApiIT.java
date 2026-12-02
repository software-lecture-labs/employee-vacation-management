package com.dogus.vacation.apitest;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.opentest4j.TestAbortedException;

import com.dogus.vacation.apitest.support.ApiRequest;
import com.dogus.vacation.apitest.support.Category;
import com.dogus.vacation.apitest.support.ApiResponse;
import com.dogus.vacation.apitest.support.Dates;
import com.dogus.vacation.apitest.support.QaData;
import com.dogus.vacation.apitest.support.QaIds;
import com.dogus.vacation.apitest.support.QaUser;
import com.dogus.vacation.apitest.support.RequiresApproval;
import com.dogus.vacation.apitest.support.RunRegistry;
import com.dogus.vacation.apitest.support.Scenario;

/** Departman ve çalışan yönetimi senaryoları ({@code API_TEST_ANALYSIS.md} §9.3). Bütün istekleri QA İK yapar. */
class OrganizationApiIT extends ApiTestBase {

    @Test
    @Scenario(id = "DEP-03", category = Category.DEPARTMENT, rule = "FR-10",
            name = "Departman ekleme",
            purpose = "İK'nın yeni departman ekleyebildiğini, 201 ve Location başlığı döndüğünü doğrulamak.",
            preconditions = "QA İK (test operatörü); koşuya özel benzersiz departman adı.",
            endpoint = "POST /api/departments",
            expected = "201; Location = /api/departments/{id}; department.name = gönderilen ad")
    void hrCreatesADepartment() {
        String name = QaData.prefix() + " Departman DEP-03";

        ApiResponse res = ApiRequest.post("/api/departments").as(QaData.operator())
                .json(Map.of("name", name))
                .step("Departman eklenir").expect(201).send();

        long id = res.id("department.id");
        QaIds.department(id);
        RunRegistry.recordCreated("Departman", id, name);
        res.expectField("department.name", name)
                .expectThat("Location başlığı yeni kaydı gösterir", "/api/departments/" + id, res.header("Location"),
                        res.header("Location") != null && res.header("Location").endsWith("/api/departments/" + id));
    }

    @Test
    @Scenario(id = "EMP-01", category = Category.EMPLOYEE, rule = "FR-06, FR-33, T4",
            name = "Çalışan ekleme ve ilk bakiyeler (T4)",
            purpose = "İK'nın yöneticili bir çalışan ekleyebildiğini ve bu yılın bakiyelerinin aynı işlemde açıldığını doğrulamak.",
            preconditions = "QA İK; yıllık QA fikstürü Yönetici A. Yeni çalışanın işe girişi 3 yıl önce, doğum yılı 1994 (yaş koruması yok).",
            endpoint = "POST /api/employees",
            expected = "201; Location; employee.manager.id = yönetici; balances: ANNUAL entitledDays 14 (kıdem 1–5 yıl), "
                    + "EXCUSE entitledDays 5; şifre cevapta yok")
    void hrCreatesAnEmployeeWithInitialBalances() {
        QaUser manager = QaData.managerA();
        Map<String, Object> body = QaData.employeeBody("Çalışan", "EMPLOYEE", manager,
                Dates.today().minusYears(3).withDayOfYear(15));

        ApiResponse res = ApiRequest.post("/api/employees").as(QaData.operator()).json(body)
                .step("Çalışan eklenir").expect(201).send();

        long id = res.id("employee.id");
        QaData.registered(id, body, manager);
        int year = Dates.today().getYear();
        res.expectField("employee.email", body.get("email"))
                .expectField("employee.manager.id", manager.id())
                .expectAbsent("employee.password")
                .expectThat("Location başlığı yeni kaydı gösterir", "/api/employees/" + id, res.header("Location"),
                        res.header("Location") != null && res.header("Location").endsWith("/api/employees/" + id))
                .expectNumber("balances.find { it.leaveType.code == 'ANNUAL' }.entitledDays", 14)
                .expectNumber("balances.find { it.leaveType.code == 'ANNUAL' }.usedDays", 0)
                .expectNumber("balances.find { it.leaveType.code == 'EXCUSE' }.entitledDays", 5)
                .expectField("balances.find { it.leaveType.code == 'ANNUAL' }.year", year);
    }

    @Test
    @Scenario(id = "EMP-04", category = Category.EMPLOYEE, rule = "FR-06 (e-posta tekilliği: CreateEmployeeHandler)",
            name = "Kayıtlı e-postayla (farklı harf büyüklüğü) çalışan eklenemez",
            purpose = "E-posta tekilliğinin büyük/küçük harften bağımsız korunduğunu doğrulamak.",
            preconditions = "Yıllık QA fikstürü Çalışan A; aynı e-postanın büyük harfli hâli. Kayıt oluşmaması beklenir.",
            endpoint = "POST /api/employees",
            expected = "409; code=DUPLICATE_VALUE; yeni kayıt oluşmaz")
    void duplicateEmailIsRejected() {
        QaUser existing = QaData.memberA();
        Map<String, Object> body = QaData.employeeBody("Kopya", "EMPLOYEE", null, Dates.today().minusYears(2));
        body.put("email", existing.email().toUpperCase(Locale.ROOT));

        ApiRequest.post("/api/employees").as(QaData.operator()).json(body)
                .step("Aynı e-posta büyük harfle gönderilir").expect(409).send()
                .expectErrorCode("DUPLICATE_VALUE");
    }

    @Test
    @Scenario(id = "EMP-07", category = Category.EMPLOYEE, rule = "FR-02, FR-06",
            name = "Yeni çalışan ilk şifresiyle giriş yapabilir",
            purpose = "İK'nın belirlediği ilk şifrenin BCrypt ile saklandığını ve girişte çalıştığını doğrulamak.",
            preconditions = "QA İK; koşuya özel ilk şifre.",
            endpoint = "POST /api/auth/login",
            expected = "Çalışan ekleme 201; ardından ilk şifreyle giriş 200 ve accessToken")
    void newEmployeeCanSignInWithTheInitialPassword() {
        Map<String, Object> body = QaData.employeeBody("Yeni Çalışan", "EMPLOYEE", null, Dates.today().minusYears(1));
        long id = ApiRequest.post("/api/employees").as(QaData.operator()).json(body)
                .step("Hazırlık: çalışan eklenir").setup().expect(201).send()
                .id("employee.id");
        QaData.registered(id, body, null);

        ApiRequest.post("/api/auth/login")
                .json(Map.of("email", body.get("email"), "password", body.get("password")))
                .step("İlk şifreyle giriş").expect(200).send()
                .expectField("employee.id", id)
                .expectPresent("accessToken");
    }

    @Test
    @RequiresApproval(property = "api.allow.hrMinimum",
            reason = "BR-13 (en az 2 aktif İK) ancak aktif İK sayısı tam 2 iken denenebilir. Kalıcı QA İK varken bu sayı "
                    + "en az 3'tür; ön koşulu sağlamak ekip İK'larının pasife alınmasını gerektirir.")
    @Scenario(id = "EMP-13", category = Category.EMPLOYEE, rule = "BR-13",
            plannedSteps = {
                    "Hazırlık: GET /api/employees?active=true ile aktif İK sayısı sayfa sayfa okunur (salt okunur)",
                    "Sayı tam 2 değilse senaryo durdurulur (ön koşul sağlanamaz)",
                    "Sayı 2 ise yalnızca QA İK hesabı için POST /api/employees/{id}/deactivate gönderilir",
                    "422 ve code=MINIMUM_ACTIVE_HR_REQUIRED kontrol edilir"},
            name = "Son iki aktif İK'dan biri pasife alınamaz (BR-13)",
            purpose = "Aktif İK sayısı 2 iken bir İK'nın pasife alınmasının 422 ile reddedildiğini doğrulamak.",
            preconditions = "Aktif İK sayısı tam 2 olmalı (salt okunur sayım). Hedef yalnızca QA İK'dır; ekip İK'larına istek gönderilmez.",
            endpoint = "POST /api/employees/{id}/deactivate",
            expected = "422; code=MINIMUM_ACTIVE_HR_REQUIRED; İK aktif kalır")
    void oneOfTheLastTwoActiveHrCannotBeDeactivated() {
        QaUser operator = QaData.operator();
        long activeHr = countActiveHr(operator);
        if (activeHr != 2) {
            throw new TestAbortedException("Ön koşul sağlanamıyor: aktif İK sayısı " + activeHr
                    + " (QA İK dahil). Senaryo yalnızca sayı 2 iken anlamlıdır; ekip İK'larına dokunulmaz.");
        }
        ApiRequest.post("/api/employees/" + operator.id() + "/deactivate").as(operator)
                .step("QA İK pasife alınmaya çalışılır").expect(422).send()
                .expectErrorCode("MINIMUM_ACTIVE_HR_REQUIRED");
    }

    @Test
    @RequiresApproval(property = "api.allow.deactivateQaUsers",
            reason = "Bir QA test kullanıcısının pasife alınmasını gerektiriyor; API'de geri aktif etme yolu yok.")
    @Scenario(id = "EMP-16", category = Category.EMPLOYEE, rule = "FR-08, BR-10",
            name = "Pasife alınan çalışan giriş yapamaz",
            purpose = "FR-08 ve BR-10: pasife alma işleminin 200 döndüğünü ve çalışanın artık token alamadığını doğrulamak.",
            preconditions = "Yıllık QA fikstürü 'Pasif Çalışan' (ilk koşuda aktif oluşturulur, bu senaryo pasife alır; "
                    + "sonraki koşularda zaten pasiftir ve işlem idempotenttir).",
            endpoint = "POST /api/employees/{id}/deactivate",
            expected = "200; employee.active=false; ardından giriş 401 INVALID_CREDENTIALS")
    void deactivatedEmployeeCanNoLongerSignIn() {
        QaUser employee = QaData.inactiveFixture();

        ApiRequest.post("/api/employees/" + employee.id() + "/deactivate").as(QaData.operator())
                .step("Çalışan pasife alınır").expect(200).send()
                .expectField("employee.active", false);
        ApiRequest.post("/api/auth/login")
                .json(Map.of("email", employee.email(), "password", employee.password()))
                .step("Pasif çalışan giriş dener").expect(401).send()
                .expectErrorCode("INVALID_CREDENTIALS");
    }

    /** Salt okunur: aktif çalışan listesindeki HR sayısı (sayfa sayfa). */
    private static long countActiveHr(QaUser hr) {
        long count = 0;
        for (int page = 0; page < 100; page++) {
            ApiResponse res = ApiRequest.get("/api/employees").as(hr).query("active", true)
                    .query("page", page).query("size", 100)
                    .step("Hazırlık: aktif İK sayısı okunur").setup().expect(200).send();
            List<String> roles = res.json().getList("employees.content.role");
            count += roles.stream().filter("HR"::equals).count();
            if (page + 1 >= res.json().getInt("employees.totalPages")) {
                break;
            }
        }
        return count;
    }
}
