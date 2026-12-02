package com.dogus.vacation.apitest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.opentest4j.TestAbortedException;

import com.dogus.vacation.apitest.support.ApiRequest;
import com.dogus.vacation.apitest.support.Category;
import com.dogus.vacation.apitest.support.ApiResponse;
import com.dogus.vacation.apitest.support.Dates;
import com.dogus.vacation.apitest.support.Leaves;
import com.dogus.vacation.apitest.support.QaData;
import com.dogus.vacation.apitest.support.QaIds;
import com.dogus.vacation.apitest.support.QaUser;
import com.dogus.vacation.apitest.support.Scenario;

/**
 * Onaylı iznin iptali ve iptal talebi senaryoları ({@code API_TEST_ANALYSIS.md} §9.7, BR-08, BR-17).
 *
 * <p>Bütün senaryolar "CAN" şeridini (Çalışan B, onaylayıcı Yönetici B) kullanır. İzinler yarından itibaren
 * başlar (başlamış izin iptal edilemez). Bakiye kontrolleri, onaydan önceki kullanılan gün esas alınarak farkla yapılır.
 */
class CancellationApiIT extends ApiTestBase {

    private static final String LEAVES = "/api/leave-requests/";
    private static final String LANE = "CAN";

    @Test
    @Scenario(id = "CAN-01", category = Category.CANCELLATION, rule = "FR-23, BR-15, T2",
            name = "Yönetici onaylı izni şirket adına iptal eder; günler iade edilir (T2)",
            purpose = "FR-23: iptalin durum, iptal eden, gerekçe ve gün iadesini birlikte yaptığını doğrulamak.",
            preconditions = "CAN şeridi çalışanının yarından sonra başlayan, onaylanmış 2 iş günlük yıllık izni.",
            endpoint = "POST /api/leave-requests/{id}/cancel",
            expected = "200; leaveRequest.status=CANCELLED; cancelledBy.id = yönetici; cancelReason dolu; usedDays onay öncesine döner")
    void managerCancelsAnApprovedLeaveAndTheDaysAreRefunded() {
        QaData.Lane lane = QaData.lane(LANE);
        QaUser manager = lane.approver();
        BigDecimal base = Leaves.usedDays(lane.user(), "ANNUAL");
        long id = Leaves.approved(lane.user(), manager, "ANNUAL", lane.cursor().take(2));
        String reason = QaData.prefix() + " proje takvimi değişti";

        ApiResponse res = ApiRequest.post(LEAVES + id + "/cancel").as(manager)
                .json(Map.of("reason", reason))
                .step("Yönetici onaylı izni iptal eder").expect(200).send()
                .expectField("leaveRequest.status", "CANCELLED")
                .expectField("leaveRequest.cancelledBy.id", manager.id())
                .expectField("leaveRequest.cancelReason", reason);
        expectUsed(res, lane.user(), base, "Günler iade edildi");
    }

    @Test
    @Scenario(id = "CAN-04", category = Category.CANCELLATION, rule = "BR-08",
            name = "Başlamış izin iptal edilemez",
            purpose = "BR-08: başlangıç günü gelmiş onaylı iznin iptal edilemediğini doğrulamak.",
            preconditions = "CAN şeridi çalışanının bugün başlayan, onaylanmış 1 günlük yıllık izni (bugün iş günü olmalı). "
                    + "Aynı gün daha önce açılmışsa o izin kullanılır.",
            endpoint = "POST /api/leave-requests/{id}/cancel",
            expected = "409; code=INVALID_STATUS_TRANSITION")
    void aStartedLeaveCannotBeCancelled() {
        LocalDate today = Dates.today();
        if (!Dates.isWorkingDay(today)) {
            throw new TestAbortedException("Bugün iş günü değil; bugün başlayan 1 günlük izin açılamıyor.");
        }
        QaData.Lane lane = QaData.lane(LANE);
        long id = approvedLeaveStartingToday(lane.user()).orElseGet(() ->
                Leaves.approved(lane.user(), lane.approver(), "ANNUAL", new Dates.Range(today, today)));

        ApiRequest.post(LEAVES + id + "/cancel").as(lane.approver())
                .json(Map.of("reason", QaData.prefix() + " başlamış izin denemesi"))
                .step("Bugün başlayan izin iptal edilmeye çalışılır").expect(409).send()
                .expectErrorCode("INVALID_STATUS_TRANSITION");
    }

    @Test
    @Scenario(id = "CR-01", category = Category.CANCELLATION, rule = "FR-25, BR-17",
            name = "Talep sahibi onaylı izni için iptal talebi açar",
            purpose = "FR-25, BR-17: iptal talebinin açıldığını ve günlerin henüz iade edilmediğini doğrulamak.",
            preconditions = "CAN şeridi çalışanının yarından sonra başlayan onaylı 2 iş günlük izni.",
            endpoint = "POST /api/leave-requests/{id}/cancel-request",
            expected = "200; leaveRequest.status=CANCEL_REQUESTED; cancelRequestReason dolu; usedDays onay öncesinden 2 fazla kalır")
    void ownerRequestsACancellationAndNoDaysAreRefundedYet() {
        QaData.Lane lane = QaData.lane(LANE);
        BigDecimal base = Leaves.usedDays(lane.user(), "ANNUAL");
        long id = Leaves.approved(lane.user(), lane.approver(), "ANNUAL", lane.cursor().take(2));
        String reason = QaData.prefix() + " plan değişti";

        ApiResponse res = ApiRequest.post(LEAVES + id + "/cancel-request").as(lane.user())
                .json(Map.of("reason", reason))
                .step("Çalışan iptal talebi açar").expect(200).send()
                .expectField("leaveRequest.status", "CANCEL_REQUESTED")
                .expectField("leaveRequest.cancelRequestReason", reason);
        expectUsed(res, lane.user(), base.add(BigDecimal.valueOf(2)), "Günler henüz iade edilmedi");
    }

    @Test
    @Scenario(id = "CR-02", category = Category.CANCELLATION, rule = "FR-25",
            name = "Talep sahibi dışındakiler iptal talebi açamaz",
            purpose = "FR-25: yöneticinin ve başka bir çalışanın iptal talebi açamadığını doğrulamak.",
            preconditions = "CAN şeridi çalışanının yarından sonra başlayan onaylı izni; Yönetici B (sahibin yöneticisi) ve "
                    + "Çalışan A (başka ekip).",
            endpoint = "POST /api/leave-requests/{id}/cancel-request",
            expected = "Yönetici ve başka çalışan için 403; code=ACTION_NOT_ALLOWED")
    void onlyTheOwnerCanRequestACancellation() {
        QaData.Lane lane = QaData.lane(LANE);
        long id = Leaves.approved(lane.user(), lane.approver(), "ANNUAL", lane.cursor().take(1));

        for (QaUser other : List.of(lane.approver(), QaData.memberA())) {
            ApiRequest.post(LEAVES + id + "/cancel-request").as(other)
                    .json(Map.of("reason", QaData.prefix() + " yetkisiz iptal talebi"))
                    .step(other.displayName() + " (" + other.role() + ") iptal talebi açmaya çalışır").expect(403).send()
                    .expectErrorCode("ACTION_NOT_ALLOWED");
        }
    }

    @Test
    @Scenario(id = "CR-05", category = Category.CANCELLATION, rule = "FR-28, BR-17, T2",
            name = "Onaylayıcı iptal talebini kabul eder; günler iade edilir (T2)",
            purpose = "FR-28, BR-17: kabulde iznin iptal edildiğini ve günlerin iade edildiğini doğrulamak.",
            preconditions = "CAN şeridi çalışanının yarından sonra başlayan onaylı 2 günlük izni ve açık iptal talebi.",
            endpoint = "POST /api/leave-requests/{id}/cancel-request/approve",
            expected = "200; leaveRequest.status=CANCELLED; cancelledBy.id = yönetici; usedDays onay öncesine döner")
    void managerApprovesTheCancellationRequest() {
        QaData.Lane lane = QaData.lane(LANE);
        QaUser manager = lane.approver();
        BigDecimal base = Leaves.usedDays(lane.user(), "ANNUAL");
        long id = Leaves.approved(lane.user(), manager, "ANNUAL", lane.cursor().take(2));
        Leaves.requestCancellation(lane.user(), id);

        ApiResponse res = ApiRequest.post(LEAVES + id + "/cancel-request/approve").as(manager)
                .step("Yönetici iptal talebini kabul eder").expect(200).send()
                .expectField("leaveRequest.status", "CANCELLED")
                .expectField("leaveRequest.cancelledBy.id", manager.id());
        expectUsed(res, lane.user(), base, "Günler iade edildi");
    }

    @Test
    @Scenario(id = "CR-07", category = Category.CANCELLATION, rule = "FR-28, BR-17",
            name = "Onaylayıcı iptal talebini reddeder; izin onaylı kalır",
            purpose = "FR-28, BR-17: gövdesiz red isteğinin kabul edildiğini, iznin APPROVED'a döndüğünü ve gün iade edilmediğini doğrulamak.",
            preconditions = "CAN şeridi çalışanının yarından sonra başlayan onaylı 2 günlük izni ve açık iptal talebi.",
            endpoint = "POST /api/leave-requests/{id}/cancel-request/reject",
            expected = "200 (gövde gönderilmeden); leaveRequest.status=APPROVED; usedDays onay öncesinden 2 fazla kalır")
    void managerRejectsTheCancellationRequest() {
        QaData.Lane lane = QaData.lane(LANE);
        QaUser manager = lane.approver();
        BigDecimal base = Leaves.usedDays(lane.user(), "ANNUAL");
        long id = Leaves.approved(lane.user(), manager, "ANNUAL", lane.cursor().take(2));
        Leaves.requestCancellation(lane.user(), id);

        ApiResponse res = ApiRequest.post(LEAVES + id + "/cancel-request/reject").as(manager)
                .step("Yönetici iptal talebini gövdesiz reddeder").expect(200).send()
                .expectField("leaveRequest.status", "APPROVED");
        expectUsed(res, lane.user(), base.add(BigDecimal.valueOf(2)), "Gün iade edilmedi");
    }

    @Test
    @Scenario(id = "CR-08", category = Category.CANCELLATION, rule = "FR-29",
            name = "Talep sahibi iptal talebinden vazgeçer",
            purpose = "FR-29: vazgeçince iznin APPROVED'a döndüğünü ve iptal gerekçesinin temizlendiğini doğrulamak.",
            preconditions = "CAN şeridi çalışanının yarından sonra başlayan onaylı izni ve açık iptal talebi.",
            endpoint = "POST /api/leave-requests/{id}/cancel-request/withdraw",
            expected = "200; leaveRequest.status=APPROVED; cancelRequestReason boş")
    void ownerWithdrawsTheCancellationRequest() {
        QaData.Lane lane = QaData.lane(LANE);
        long id = Leaves.approved(lane.user(), lane.approver(), "ANNUAL", lane.cursor().take(1));
        Leaves.requestCancellation(lane.user(), id);

        ApiRequest.post(LEAVES + id + "/cancel-request/withdraw").as(lane.user())
                .step("Çalışan iptal talebinden vazgeçer").expect(200).send()
                .expectField("leaveRequest.status", "APPROVED")
                .expectAbsent("leaveRequest.cancelRequestReason");
    }

    /** Aynı gün önceki bir koşuda açılmış, bugün başlayan onaylı QA izni (CAN-04 ön koşulu yeniden kullanılır). */
    private static Optional<Long> approvedLeaveStartingToday(QaUser owner) {
        String today = Dates.today().toString();
        List<Map<String, Object>> leaves = ApiRequest.get(LEAVES + "mine").as(owner).query("status", "APPROVED")
                .query("size", 100).step("Hazırlık: bugün başlayan onaylı izin aranır").setup().expect(200).send()
                .json().getList("leaves.content");
        Optional<Long> found = leaves.stream()
                .filter(l -> today.equals(String.valueOf(l.get("startDate"))))
                .map(l -> ((Number) l.get("id")).longValue())
                .findFirst();
        found.ifPresent(QaIds::leave);
        return found;
    }

    private static void expectUsed(ApiResponse res, QaUser user, BigDecimal expected, String description) {
        BigDecimal used = Leaves.usedDays(user, "ANNUAL");
        res.expectThat(description + " (kullanılan gün)", expected, used, LeaveRequestApiIT.same(expected, used));
    }
}
