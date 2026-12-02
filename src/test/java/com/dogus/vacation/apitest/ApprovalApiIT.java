package com.dogus.vacation.apitest;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.opentest4j.TestAbortedException;

import com.dogus.vacation.apitest.support.ApiRequest;
import com.dogus.vacation.apitest.support.Category;
import com.dogus.vacation.apitest.support.ApiResponse;
import com.dogus.vacation.apitest.support.Cleanup;
import com.dogus.vacation.apitest.support.Dates;
import com.dogus.vacation.apitest.support.Leaves;
import com.dogus.vacation.apitest.support.QaData;
import com.dogus.vacation.apitest.support.QaUser;
import com.dogus.vacation.apitest.support.RequiresSecondQaHr;
import com.dogus.vacation.apitest.support.Scenario;

/**
 * Onay bekleyenler, onay ve red senaryoları ({@code API_TEST_ANALYSIS.md} §9.6, BR-07).
 *
 * <p>Yöneticisiz çalışanın ve İK'ların talepleri ekip İK'larının listesinde de görünür; bu talepler test
 * sonunda {@link Cleanup#rejectIfPending} ile karara bağlanır (yalnızca bu koşunun QA talepleri). İK talepleri
 * bakiye kullanmayan SICK türüyle açılır.
 */
class ApprovalApiIT extends ApiTestBase {

    private static final String LEAVES = "/api/leave-requests";

    @Test
    @RequiresSecondQaHr(reason = "İK'nın listesinde diğer İK'ların taleplerinin görünüp kendi talebinin görünmediğini "
            + "kanıtlamak için talep sahibi olacak ikinci bir QA İK gerekiyor; ekip İK'ları kullanılmıyor.")
    @Scenario(id = "APR-01", category = Category.APPROVAL, rule = "FR-20, BR-07",
            name = "Onay bekleyenler listesi BR-07'ye göre süzülür",
            purpose = "Yöneticinin yalnızca ekibini, İK'nın yöneticisiz çalışanları ve diğer İK'ları gördüğünü, "
                    + "kimsenin kendi talebini görmediğini doğrulamak.",
            preconditions = "Paylaşılan bekleyen talep (Yönetici A ekibi); Çalışan B'nin talebi (Yönetici B ekibi); "
                    + "yöneticisiz 'Yeni Başlayan' fikstürünün SICK talebi; ikinci QA İK'nın SICK talebi.",
            endpoint = "GET /api/leave-requests/pending",
            expected = "200; Yönetici A: kendi ekibinin talebi var, B ekibi ve yöneticisiz çalışan yok; QA İK: yöneticisiz "
                    + "çalışan ve ikinci İK talebi var, yöneticili çalışan yok; ikinci İK: kendi talebi yok")
    void pendingListFollowsTheApprovalRule() {
        QaUser hr = QaData.operator();
        QaUser secondHr = QaData.prepared(QaData.secondHr(), hr);
        QaUser noManager = QaData.prepared(QaData.newcomer(), hr);
        QaData.Lane teamB = QaData.lane("CAN");
        long a = Leaves.sharedPending();
        long b = Leaves.submit(teamB.user(), "ANNUAL", teamB.cursor().take(1));
        long n = Leaves.submit(noManager, "SICK", QaData.cursorOf(noManager).take(1));
        long h = Leaves.submit(secondHr, "SICK", QaData.cursorOf(secondHr).take(1));
        try {
            List<Long> managerView = ids(pending(QaData.managerA()));
            List<Long> secondHrView = ids(pending(secondHr));
            ApiResponse hrPending = pending(hr);
            List<Long> hrView = ids(hrPending);

            hrPending.expectThat("Yönetici A kendi ekibinin talebini görür", a, managerView, managerView.contains(a))
                    .expectThat("Yönetici A, B ekibini görmez", "yok: " + b, managerView, !managerView.contains(b))
                    .expectThat("Yönetici A yöneticisiz çalışanı görmez", "yok: " + n, managerView, !managerView.contains(n))
                    .expectThat("İK yöneticisiz çalışanı görür", n, hrView, hrView.contains(n))
                    .expectThat("İK diğer İK'nın talebini görür", h, hrView, hrView.contains(h))
                    .expectThat("İK, yöneticisi aktif çalışanı görmez", "yok: " + a, hrView, !hrView.contains(a))
                    .expectThat("İkinci İK kendi talebini görmez", "yok: " + h, secondHrView, !secondHrView.contains(h));
        } finally {
            Cleanup.rejectIfPending(hr, n);
            Cleanup.rejectIfPending(hr, h);
        }
    }

    @Test
    @Scenario(id = "APR-02", category = Category.APPROVAL, rule = "FR-21, T1",
            name = "Yönetici ekibinin talebini onaylar; bakiye düşer (T1)",
            purpose = "FR-21: onayın durum, onaylayan ve bakiye düşümünü birlikte yaptığını doğrulamak.",
            preconditions = "APR şeridi çalışanının bekleyen 3 iş günlük yıllık izin talebi; yöneticisi Yönetici A.",
            endpoint = "POST /api/leave-requests/{id}/approve",
            expected = "200; status=APPROVED; approver.id = yönetici; decidedAt dolu; yıllık izin usedDays 3 artar")
    void managerApprovesAndTheDaysAreDeducted() {
        QaData.Lane lane = QaData.lane("APR");
        QaUser manager = lane.approver();
        BigDecimal before = Leaves.usedDays(lane.user(), "ANNUAL");
        long id = Leaves.submit(lane.user(), "ANNUAL", lane.cursor().take(3));

        ApiRequest.post(LEAVES + "/" + id + "/approve").as(manager)
                .step("Yönetici onaylar").expect(200).send()
                .expectField("leave.status", "APPROVED")
                .expectField("leave.approver.id", manager.id())
                .expectPresent("leave.decidedAt");
        ApiRequest.get("/api/employees/" + lane.user().id() + "/leave-balances").as(manager)
                .step("Onay sonrası bakiye").expect(200).send()
                .expectNumber("balances.find { it.leaveType.code == 'ANNUAL' }.usedDays", before.add(BigDecimal.valueOf(3)));
    }

    @Test
    @Scenario(id = "APR-03", category = Category.APPROVAL, rule = "BR-07",
            name = "Başka ekibin yöneticisi onaylayamaz",
            purpose = "BR-07: yalnızca talep sahibinin yöneticisinin karar verebildiğini doğrulamak.",
            preconditions = "Koşunun paylaşılan bekleyen talebi (Yönetici A ekibi); Yönetici B (başka ekip). Talep değişmemeli.",
            endpoint = "POST /api/leave-requests/{id}/approve",
            expected = "403; code=ACTION_NOT_ALLOWED")
    void anotherManagerCannotApprove() {
        long id = Leaves.sharedPending();

        ApiRequest.post(LEAVES + "/" + id + "/approve").as(QaData.managerB())
                .step("Başka ekibin yöneticisi onaylamaya çalışır").expect(403).send()
                .expectErrorCode("ACTION_NOT_ALLOWED");
    }

    @Test
    @Scenario(id = "APR-04", category = Category.APPROVAL, rule = "BR-07",
            name = "Yöneticisi aktifken İK onaylayamaz",
            purpose = "BR-07: aktif yöneticisi olan çalışanın talebine İK'nın karar veremediğini doğrulamak.",
            preconditions = "Koşunun paylaşılan bekleyen talebi (yöneticisi aktif); QA İK. Talep değişmemeli.",
            endpoint = "POST /api/leave-requests/{id}/approve",
            expected = "403; code=ACTION_NOT_ALLOWED")
    void hrCannotApproveWhileTheManagerIsActive() {
        long id = Leaves.sharedPending();

        ApiRequest.post(LEAVES + "/" + id + "/approve").as(QaData.operator())
                .step("QA İK onaylamaya çalışır").expect(403).send()
                .expectErrorCode("ACTION_NOT_ALLOWED");
    }

    @Test
    @Scenario(id = "APR-05", category = Category.APPROVAL, rule = "BR-07",
            name = "Yöneticisiz çalışanın talebini İK onaylar",
            purpose = "BR-07: yöneticisi olmayan çalışanın talebine herhangi bir aktif İK'nın karar verebildiğini doğrulamak.",
            preconditions = "Yöneticisiz 'Yeni Başlayan' fikstürünün bekleyen SICK talebi (bakiye kullanmaz). Talep ekip İK'larının "
                    + "listesinde de görünür; test sonunda karara bağlanmış olur (onay olmazsa QA İK reddeder).",
            endpoint = "POST /api/leave-requests/{id}/approve",
            expected = "200; status=APPROVED; approver.id = QA İK")
    void hrApprovesTheRequestOfAnEmployeeWithoutAManager() {
        QaUser hr = QaData.operator();
        QaUser noManager = QaData.prepared(QaData.newcomer(), hr);
        long id = Leaves.submit(noManager, "SICK", QaData.cursorOf(noManager).take(1));
        try {
            ApiRequest.post(LEAVES + "/" + id + "/approve").as(hr)
                    .step("QA İK onaylar").expect(200).send()
                    .expectField("leave.status", "APPROVED")
                    .expectField("leave.approver.id", hr.id());
        } finally {
            Cleanup.rejectIfPending(hr, id);
        }
    }

    @Test
    @RequiresSecondQaHr(reason = "Bir İK'nın kendi talebine karar verememesi ve talebe başka bir İK'nın karar vermesi "
            + "için iki ayrı İK hesabı gerekiyor; ekip İK'ları kullanılmıyor.")
    @Scenario(id = "APR-06", category = Category.APPROVAL, rule = "FR-24, BR-07",
            name = "İK kendi talebini onaylayamaz; başka İK onaylar",
            purpose = "FR-24 ve BR-07: İK talebinin kendisi tarafından onaylanamadığını, başka bir İK tarafından onaylandığını doğrulamak.",
            preconditions = "İkinci QA İK'nın SICK talebi (bakiye kullanmaz); QA İK (operatör).",
            endpoint = "POST /api/leave-requests/{id}/approve",
            expected = "Talep sahibi İK: 403 code=SELF_APPROVAL_NOT_ALLOWED; diğer QA İK: 200 status=APPROVED")
    void hrCannotApproveOwnRequestButAnotherHrCan() {
        QaUser hr = QaData.operator();
        QaUser secondHr = QaData.prepared(QaData.secondHr(), hr);
        long id = Leaves.submit(secondHr, "SICK", QaData.cursorOf(secondHr).take(1));
        try {
            ApiRequest.post(LEAVES + "/" + id + "/approve").as(secondHr)
                    .step("İK kendi talebini onaylamaya çalışır").expect(403).send()
                    .expectErrorCode("SELF_APPROVAL_NOT_ALLOWED");
            ApiRequest.post(LEAVES + "/" + id + "/approve").as(hr)
                    .step("Diğer QA İK onaylar").expect(200).send()
                    .expectField("leave.status", "APPROVED")
                    .expectField("leave.approver.id", hr.id());
        } finally {
            Cleanup.rejectIfPending(hr, id);
        }
    }

    @Test
    @Scenario(id = "APR-07", category = Category.APPROVAL, rule = "BR-05, T1",
            name = "Onay anında bakiye yetmezse onay geri alınır (T1)",
            purpose = "BR-05: talep açılışta geçse bile onayda bakiye yeniden kontrol edilir; yetmezse talep PENDING kalır.",
            preconditions = "Çalışan A fikstürü (yöneticisi Yönetici A); kalan yıllık izin K gün ölçülür. (K−1) ve 2 iş günlük iki "
                    + "bekleyen talep açılır; ilki onaylanınca kalan 1 gün olur. Bu yıl içinde K+1 iş günü kalmış olmalı.",
            endpoint = "POST /api/leave-requests/{id}/approve",
            expected = "422; code=INSUFFICIENT_BALANCE; ikinci talep PENDING kalır, geçmişi 1 satır; usedDays yalnızca ilk talep kadar artar")
    void approvalIsRolledBackWhenTheBalanceNoLongerCovers() {
        QaUser manager = QaData.managerA();
        QaUser member = QaData.prepared(QaData.memberA(), manager);
        BigDecimal usedBefore = Leaves.usedDays(member, "ANNUAL");
        BigDecimal remaining = Leaves.remainingDays(member, "ANNUAL");
        if (remaining == null || remaining.intValue() < 2) {
            throw new TestAbortedException("Ön koşul sağlanamadı: Çalışan A'nın kalan yıllık izni en az 2 gün olmalı (" + remaining + ").");
        }
        int first = remaining.intValue() - 1;
        Dates.Cursor cursor = QaData.cursorOf(member);
        long firstId = Leaves.submit(member, "ANNUAL", cursor.take(first));
        long secondId = Leaves.submit(member, "ANNUAL", cursor.take(2));
        Leaves.approve(manager, firstId);

        ApiRequest.post(LEAVES + "/" + secondId + "/approve").as(manager)
                .step("İkinci talep onaylanmaya çalışılır (kalan 1, talep 2)").expect(422).send()
                .expectErrorCode("INSUFFICIENT_BALANCE");
        ApiResponse detail = ApiRequest.get(LEAVES + "/" + secondId).as(member)
                .step("İkinci talebin durumu").expect(200).send()
                .expectField("leave.status", "PENDING")
                .expectField("history.size()", 1);
        BigDecimal used = Leaves.usedDays(member, "ANNUAL");
        BigDecimal expected = usedBefore.add(BigDecimal.valueOf(first));
        detail.expectThat("Kullanılan gün yalnızca ilk talep kadar arttı", expected, used, LeaveRequestApiIT.same(expected, used));
    }

    @Test
    @Scenario(id = "REJ-01", category = Category.APPROVAL, rule = "FR-22, BR-09",
            name = "Yönetici talebi gerekçeyle reddeder",
            purpose = "FR-22, BR-09: reddin gerekçeyle kaydedildiğini ve bakiyenin değişmediğini doğrulamak.",
            preconditions = "APR şeridi çalışanının bekleyen 2 iş günlük yıllık izin talebi; yöneticisi Yönetici A.",
            endpoint = "POST /api/leave-requests/{id}/reject",
            expected = "200; status=REJECTED; decisionNote = gönderilen gerekçe; approver.id = yönetici; usedDays değişmez")
    void managerRejectsWithAReason() {
        QaData.Lane lane = QaData.lane("APR");
        QaUser manager = lane.approver();
        BigDecimal before = Leaves.usedDays(lane.user(), "ANNUAL");
        long id = Leaves.submit(lane.user(), "ANNUAL", lane.cursor().take(2));
        String reason = QaData.prefix() + " ekip o hafta yoğun";

        ApiResponse res = ApiRequest.post(LEAVES + "/" + id + "/reject").as(manager)
                .json(Map.of("reason", reason))
                .step("Yönetici gerekçeyle reddeder").expect(200).send()
                .expectField("leave.status", "REJECTED")
                .expectField("leave.decisionNote", reason)
                .expectField("leave.approver.id", manager.id());
        BigDecimal after = Leaves.usedDays(lane.user(), "ANNUAL");
        res.expectThat("Kullanılan gün değişmedi", before, after, LeaveRequestApiIT.same(before, after));
    }

    private static ApiResponse pending(QaUser viewer) {
        return ApiRequest.get(LEAVES + "/pending").as(viewer).query("size", 100)
                .step(viewer.displayName() + " onay bekleyenlerini ister").expect(200).send();
    }

    private static List<Long> ids(ApiResponse pending) {
        return LeaveRequestApiIT.longs(pending.json().getList("items.content.leave.id"));
    }
}
