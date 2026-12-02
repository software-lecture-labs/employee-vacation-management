package com.dogus.vacation.apitest;

import org.junit.jupiter.api.Test;
import org.opentest4j.TestAbortedException;

import com.dogus.vacation.apitest.support.ApiRequest;
import com.dogus.vacation.apitest.support.Category;
import com.dogus.vacation.apitest.support.ApiResponse;
import com.dogus.vacation.apitest.support.Dates;
import com.dogus.vacation.apitest.support.QaData;
import com.dogus.vacation.apitest.support.QaUser;
import com.dogus.vacation.apitest.support.RequiresApproval;
import com.dogus.vacation.apitest.support.Scenario;

/** Bakiye görüntüleme ve yıllık hak ediş senaryoları ({@code API_TEST_ANALYSIS.md} §9.5). */
class BalanceApiIT extends ApiTestBase {

    private static final String ACCRUAL_REASON = "Yıllık hak ediş bütün aktif çalışanlara (ekip kullanıcıları dahil) "
            + "yeni yılın bakiyelerini açar; aynı yıl yalnızca bir kez çalışır ve geri alınamaz.";

    @Test
    @Scenario(id = "BAL-01", category = Category.BALANCE, rule = "FR-32",
            name = "Kendi bakiyelerini görme",
            purpose = "Çalışanın bu yılki bakiyelerini (hak edilen, kullanılan, kalan) görebildiğini doğrulamak.",
            preconditions = "Yıllık QA fikstürü Çalışan A: işe girişi 3 yıl önce (yıllık 14, mazeret 5 gün hak). Kullanılan "
                    + "gün APR-07 nedeniyle 0'dan farklı olabilir; kontrol kalan = hak − kullanılan tutarlılığıyla yapılır. Salt okunur.",
            endpoint = "GET /api/leave-balances/mine",
            expected = "200; year = bu yıl; ANNUAL entitledDays 14, EXCUSE entitledDays 5; her türde remainingDays = "
                    + "entitledDays − usedDays")
    void employeeSeesOwnBalances() {
        ApiRequest.get("/api/leave-balances/mine").as(QaData.memberA())
                .step("Çalışan kendi bakiyesini ister").expect(200).send()
                .expectField("year", Dates.today().getYear())
                .expectNumber("balances.find { it.leaveType.code == 'ANNUAL' }.entitledDays", 14)
                .expectNumber("balances.find { it.leaveType.code == 'EXCUSE' }.entitledDays", 5);
        consistent(QaData.memberA(), "ANNUAL");
        consistent(QaData.memberA(), "EXCUSE");
    }

    private static void consistent(QaUser user, String code) {
        ApiResponse res = ApiRequest.get("/api/leave-balances/mine").as(user)
                .step(code + " bakiyesinin tutarlılığı").expect(200).send();
        String base = "balances.find { it.leaveType.code == '" + code + "' }.";
        var entitled = res.number(base + "entitledDays");
        var used = res.number(base + "usedDays");
        var remaining = res.number(base + "remainingDays");
        res.expectThat(code + ": kalan = hak − kullanılan", entitled + " − " + used, remaining,
                entitled != null && used != null && remaining != null && entitled.subtract(used).compareTo(remaining) == 0);
    }

    @Test
    @Scenario(id = "BAL-04", category = Category.BALANCE, rule = "FR-32",
            name = "Yönetici kendi ekibinden birinin bakiyesini görür",
            purpose = "FR-32: yöneticinin doğrudan bağlı çalışanının bakiyesini görebildiğini doğrulamak.",
            preconditions = "Yıllık QA fikstürleri Yönetici A ve ona bağlı Çalışan A. Salt okunur.",
            endpoint = "GET /api/employees/{id}/leave-balances",
            expected = "200; employee.id = ekip üyesi; balances dolu (ANNUAL 14)")
    void managerSeesOwnTeamMember() {
        QaUser member = QaData.memberA();

        ApiRequest.get("/api/employees/" + member.id() + "/leave-balances").as(QaData.managerA())
                .step("Yönetici ekip üyesinin bakiyesini ister").expect(200).send()
                .expectField("employee.id", member.id())
                .expectField("year", Dates.today().getYear())
                .expectNumber("balances.find { it.leaveType.code == 'ANNUAL' }.entitledDays", 14);
    }

    @Test
    @Scenario(id = "BAL-05", category = Category.BALANCE, rule = "FR-32 (yönetici yalnızca kendi ekibini görür: GetEmployeeBalancesHandler)",
            name = "Yönetici başka ekipten birinin bakiyesini göremez",
            purpose = "Kayda bağlı yetki: yöneticinin yalnızca kendi ekibini görebildiğini doğrulamak.",
            preconditions = "Yıllık QA fikstürleri: Yönetici A ve başka ekipten Çalışan B. Salt okunur.",
            endpoint = "GET /api/employees/{id}/leave-balances",
            expected = "403; code=ACTION_NOT_ALLOWED")
    void managerCannotSeeAnotherTeam() {
        QaUser outsider = QaData.memberB();

        ApiRequest.get("/api/employees/" + outsider.id() + "/leave-balances").as(QaData.managerA())
                .step("Yönetici başka ekipten birinin bakiyesini ister").expect(403).send()
                .expectErrorCode("ACTION_NOT_ALLOWED");
    }

    @Test
    @RequiresApproval(property = "api.allow.accrual", reason = ACCRUAL_REASON)
    @Scenario(id = "ACC-01", category = Category.BALANCE, rule = "FR-34, T3",
            plannedSteps = {
                    "QA İK token'ı ile POST /api/leave-balances/accruals?year=<gelecek yıl> gönderilir",
                    "201, year = gelecek yıl, runAt dolu ve accruedEmployees ≥ 1 kontrol edilir"},
            name = "Gelecek yıl için yıllık hak ediş",
            purpose = "T3: İK'nın gelecek yılın hak edişini çalıştırabildiğini doğrulamak.",
            preconditions = "Gelecek yıl için hak ediş daha önce çalıştırılmamış olmalı. Etkisi bütün aktif çalışanlara yayılır.",
            endpoint = "POST /api/leave-balances/accruals",
            expected = "201; year = gelecek yıl; accruedEmployees ≥ 1; runAt dolu")
    void hrRunsNextYearsAccrual() {
        int nextYear = Dates.today().getYear() + 1;

        ApiResponse res = ApiRequest.post("/api/leave-balances/accruals").as(QaData.operator())
                .query("year", nextYear)
                .step("Gelecek yılın hak edişi çalıştırılır").expect(201).send()
                .expectField("year", nextYear)
                .expectPresent("runAt");
        res.expectThat("En az bir çalışana bakiye açıldı", "≥ 1", res.number("accruedEmployees"),
                res.number("accruedEmployees") != null && res.number("accruedEmployees").signum() > 0);
    }

    @Test
    @RequiresApproval(property = "api.allow.accrual", reason = ACCRUAL_REASON)
    @Scenario(id = "ACC-02", category = Category.BALANCE, rule = "BR-11",
            plannedSteps = {
                    "Hazırlık: gelecek yılın hak edişi bir kez çalıştırılır (201 veya zaten çalışmışsa 409 kabul edilir)",
                    "Aynı yıl için hak ediş ikinci kez gönderilir",
                    "409 ve code=ACCRUAL_ALREADY_RUN kontrol edilir"},
            name = "Aynı yılın hak edişi ikinci kez çalıştırılamaz (BR-11)",
            purpose = "Hak edişin aynı yıl için ikinci kez reddedildiğini doğrulamak.",
            preconditions = "Gelecek yılın hak edişi bir kez çalıştırılmış olmalı (ACC-01 veya bu testin hazırlık adımı).",
            endpoint = "POST /api/leave-balances/accruals",
            expected = "409; code=ACCRUAL_ALREADY_RUN")
    void secondAccrualForTheSameYearIsRejected() {
        int nextYear = Dates.today().getYear() + 1;
        QaUser hr = QaData.operator();
        ApiResponse first = ApiRequest.post("/api/leave-balances/accruals").as(hr).query("year", nextYear)
                .step("Hazırlık: hak edişin bir kez çalışmış olması sağlanır").setup().send();
        if (first.status() != 201 && first.status() != 409) {
            throw new TestAbortedException("Ön koşul sağlanamadı: ilk hak ediş HTTP " + first.status() + " döndü.");
        }

        ApiRequest.post("/api/leave-balances/accruals").as(hr).query("year", nextYear)
                .step("Aynı yıl ikinci kez çalıştırılır").expect(409).send()
                .expectErrorCode("ACCRUAL_ALREADY_RUN");
    }
}
