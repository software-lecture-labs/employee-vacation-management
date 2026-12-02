package com.dogus.vacation.apitest;

import java.math.BigDecimal;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.dogus.vacation.apitest.support.ApiRequest;
import com.dogus.vacation.apitest.support.Category;
import com.dogus.vacation.apitest.support.ApiResponse;
import com.dogus.vacation.apitest.support.Dates;
import com.dogus.vacation.apitest.support.Leaves;
import com.dogus.vacation.apitest.support.QaData;
import com.dogus.vacation.apitest.support.QaUser;
import com.dogus.vacation.apitest.support.Scenario;

/**
 * İzin talebi açma, listeleme, detay ve geri çekme senaryoları ({@code API_TEST_ANALYSIS.md} §9.6).
 *
 * <p>Talepler koşunun "LR" şeridindeki tek çalışan üzerinde açılır; tarihler çalışanın imlecinden çakışmadan
 * alınır. Talebi değiştirmeyen senaryolar (detay, yetkisiz geri çekme) {@link Leaves#sharedPending()} talebini
 * paylaşır.
 */
class LeaveRequestApiIT extends ApiTestBase {

    private static final String LEAVES = "/api/leave-requests";

    @Test
    @Scenario(id = "LR-01", category = Category.LEAVE_REQUEST, rule = "FR-14, FR-15, BR-01, BR-16",
            name = "Cuma–Salı yıllık izin talebi 3 iş günüdür",
            purpose = "FR-14, BR-01: talebin açıldığını, hafta sonunun sayılmadığını ve geçmişe ilk satırın yazıldığını doğrulamak.",
            preconditions = "Koşunun LR şeridi çalışanı (yıllık 14 gün); imleçteki ilk Cuma–Salı aralığı (bu yıl içinde).",
            endpoint = "POST /api/leave-requests",
            expected = "201; Location; leave.workingDays=3; status=PENDING; detayda history 1 satır (fromStatus=null, toStatus=PENDING)")
    void fridayToTuesdayIsThreeWorkingDays() {
        QaData.Lane lane = QaData.lane("LR");
        Dates.Range range = lane.cursor().takeFridayToTuesday();

        ApiResponse res = ApiRequest.post(LEAVES).as(lane.user())
                .json(Leaves.body("ANNUAL", range, "aile ziyareti"))
                .step("Cuma–Salı yıllık izin talebi açılır").expect(201).send();
        long id = res.id("leave.id");
        Leaves.recordLeave(id, lane.user(), "ANNUAL", range);
        res.expectNumber("leave.workingDays", 3)
                .expectField("leave.status", "PENDING")
                .expectField("leave.employee.id", lane.user().id())
                .expectThat("Location başlığı yeni talebi gösterir", LEAVES + "/" + id, res.header("Location"),
                        res.header("Location") != null && res.header("Location").endsWith(LEAVES + "/" + id));

        ApiRequest.get(LEAVES + "/" + id).as(lane.user())
                .step("Talep detayı ve geçmişi okunur").expect(200).send()
                .expectField("history.size()", 1)
                .expectAbsent("history[0].fromStatus")
                .expectField("history[0].toStatus", "PENDING");
    }

    @Test
    @Scenario(id = "LR-02", category = Category.LEAVE_REQUEST, rule = "BR-06",
            name = "Geçmiş tarihe talep açılamaz",
            purpose = "BR-06: başlangıcı bugünden önce olan talebin doğrulamada reddedildiğini doğrulamak.",
            preconditions = "Koşunun LR şeridi çalışanı. Talep oluşmaması beklenir.",
            endpoint = "POST /api/leave-requests",
            expected = "400; code=VALIDATION_FAILED; fieldErrors içinde startDate")
    void pastStartDateIsRejected() {
        QaUser employee = QaData.lane("LR").user();
        Dates.Range past = new Dates.Range(Dates.today().minusDays(1), Dates.today());

        ApiResponse res = ApiRequest.post(LEAVES).as(employee)
                .json(Leaves.body("ANNUAL", past, "geçmiş tarih denemesi"))
                .step("Dünden başlayan talep gönderilir").expect(400).send()
                .expectErrorCode("VALIDATION_FAILED");
        List<String> fields = res.json().getList("fieldErrors.field");
        res.expectThat("fieldErrors içinde startDate", "startDate", fields, fields.contains("startDate"));
    }

    @Test
    @Scenario(id = "LR-06", category = Category.LEAVE_REQUEST, rule = "FR-17",
            name = "Çakışan ikinci talep açılamaz",
            purpose = "FR-17: aynı çalışanın bekleyen bir talebiyle kesişen ikinci talebin reddedildiğini doğrulamak.",
            preconditions = "LR şeridi çalışanının bekleyen 1 iş günlük talebi; ikinci talep aynı gün.",
            endpoint = "POST /api/leave-requests",
            expected = "409; code=OVERLAPPING_LEAVE_REQUEST")
    void overlappingRequestIsRejected() {
        QaData.Lane lane = QaData.lane("LR");
        Dates.Range first = lane.cursor().take(1);
        Leaves.submit(lane.user(), "ANNUAL", first);
        Dates.Range overlapping = new Dates.Range(first.start(), first.end());

        ApiRequest.post(LEAVES).as(lane.user())
                .json(Leaves.body("ANNUAL", overlapping, "çakışma denemesi"))
                .step("İlk talebin son gününe ikinci talep").expect(409).send()
                .expectErrorCode("OVERLAPPING_LEAVE_REQUEST");
    }

    @Test
    @Scenario(id = "LR-08", category = Category.LEAVE_REQUEST, rule = "FR-16, BR-05",
            name = "Bakiyeyi aşan yıllık izin talebi reddedilir",
            purpose = "FR-16, BR-05: kalan bakiye yetmediğinde talebin 422 ile reddedildiğini doğrulamak.",
            preconditions = "Yıllık QA fikstürü 'Yeni Başlayan': bu yıl işe girdi, yıllık izin bakiyesi 0 gün (FR-33). "
                    + "Talep oluşmaması beklenir.",
            endpoint = "POST /api/leave-requests",
            expected = "422; code=INSUFFICIENT_BALANCE; mesajda talep 1 gün, kalan 0 gün")
    void requestBeyondTheBalanceIsRejected() {
        QaUser newcomer = QaData.prepared(QaData.newcomer(), QaData.operator());
        ApiResponse res = ApiRequest.post(LEAVES).as(newcomer)
                .json(Leaves.body("ANNUAL", QaData.cursorOf(newcomer).peek(1), "bakiye denemesi"))
                .step("Yıllık izni 0 gün olan çalışan 1 günlük talep açar").expect(422).send()
                .expectErrorCode("INSUFFICIENT_BALANCE");
        String message = res.json().getString("message");
        res.expectThat("Mesaj talep ve kalan günü içerir", "talep 1 gün, kalan 0 gün", message,
                message != null && message.contains("talep 1 gün") && message.contains("kalan 0 gün"));
    }

    @Test
    @Scenario(id = "LR-09", category = Category.LEAVE_REQUEST, rule = "BR-04",
            name = "Mazeret izni yılda 5 günü aşamaz (bekleyen talepler dahil)",
            purpose = "BR-04: bekleyen 3 günlük mazeret talebi varken 3 gün daha istenince sınırın aşıldığını doğrulamak.",
            preconditions = "Koşunun APR şeridi çalışanı (bu şeritte başka mazeret talebi yok); bekleyen 3 iş günlük mazeret "
                    + "talebi; ikinci talep çakışmayan 3 iş günü.",
            endpoint = "POST /api/leave-requests",
            expected = "422; code=EXCUSE_LEAVE_LIMIT_EXCEEDED")
    void excuseLeaveCannotExceedFiveDays() {
        QaData.Lane lane = QaData.lane("APR");
        Leaves.submit(lane.user(), "EXCUSE", lane.cursor().take(3));

        ApiRequest.post(LEAVES).as(lane.user())
                .json(Leaves.body("EXCUSE", lane.cursor().peek(3), "ikinci mazeret"))
                .step("3 gün daha mazeret istenir (toplam 6)").expect(422).send()
                .expectErrorCode("EXCUSE_LEAVE_LIMIT_EXCEEDED");
    }

    @Test
    @Scenario(id = "LR-14", category = Category.LEAVE_REQUEST, rule = "FR-19",
            name = "Kendi taleplerini listeleme ve durum filtresi",
            purpose = "FR-19: listede yalnızca kendi taleplerinin geldiğini ve status filtresinin çalıştığını doğrulamak.",
            preconditions = "LR şeridi çalışanının biri bekleyen, biri geri çekilmiş iki talebi (şeritte başka talepler de olabilir).",
            endpoint = "GET /api/leave-requests/mine",
            expected = "200; filtresiz listede iki talep var ve bütün kayıtlar bu çalışanın; status=PENDING listesinde "
                    + "bekleyen talep var, geri çekilen yok, bütün durumlar PENDING")
    void listsOnlyOwnRequestsWithStatusFilter() {
        QaData.Lane lane = QaData.lane("LR");
        QaUser member = lane.user();
        long pending = Leaves.submit(member, "ANNUAL", lane.cursor().take(1));
        long withdrawn = Leaves.submit(member, "ANNUAL", lane.cursor().take(1));
        ApiRequest.post(LEAVES + "/" + withdrawn + "/withdraw").as(member)
                .step("Hazırlık: ikinci talep geri çekilir").setup().expect(200).send();

        ApiResponse all = ApiRequest.get(LEAVES + "/mine").as(member).query("size", 100)
                .step("Filtresiz liste").expect(200).send();
        List<Long> ids = longs(all.json().getList("leaves.content.id"));
        List<Long> owners = longs(all.json().getList("leaves.content.employee.id"));
        all.expectThat("İki talep de listede", pending + ", " + withdrawn, ids, ids.containsAll(List.of(pending, withdrawn)))
                .expectThat("Bütün kayıtlar bu çalışanın", member.id(), owners,
                        owners.stream().allMatch(o -> o == member.id()));

        ApiResponse filtered = ApiRequest.get(LEAVES + "/mine").as(member).query("status", "PENDING").query("size", 100)
                .step("status=PENDING filtresi").expect(200).send();
        List<Long> pendingIds = longs(filtered.json().getList("leaves.content.id"));
        List<String> statuses = filtered.json().getList("leaves.content.status");
        filtered.expectThat("Bekleyen talep listede", pending, pendingIds, pendingIds.contains(pending))
                .expectThat("Geri çekilen talep listede yok", "yok: " + withdrawn, pendingIds, !pendingIds.contains(withdrawn))
                .expectThat("Bütün durumlar PENDING", "PENDING", statuses, statuses.stream().allMatch("PENDING"::equals));
    }

    @Test
    @Scenario(id = "LR-15", category = Category.LEAVE_REQUEST, rule = "FR-19",
            name = "Talep detayını sahibi, yöneticisi ve İK görür",
            purpose = "FR-19: detay ve geçmişin yetkili üç kişiye açık olduğunu doğrulamak.",
            preconditions = "Koşunun paylaşılan bekleyen talebi (LR şeridi); sahibinin yöneticisi Yönetici A; QA İK.",
            endpoint = "GET /api/leave-requests/{id}",
            expected = "Sahibi, yöneticisi ve İK için 200; leave.id doğru; history dolu")
    void ownerManagerAndHrSeeTheDetail() {
        long id = Leaves.sharedPending();

        for (QaUser viewer : List.of(QaData.lane("LR").user(), QaData.lane("LR").approver(), QaData.operator())) {
            ApiRequest.get(LEAVES + "/" + id).as(viewer)
                    .step(viewer.displayName() + " (" + viewer.role() + ") detayı ister").expect(200).send()
                    .expectField("leave.id", id)
                    .expectPresent("history[0]");
        }
    }

    @Test
    @Scenario(id = "LR-16", category = Category.LEAVE_REQUEST, rule = "FR-19 (detayı kimin görebileceği: GetLeaveDetailHandler)",
            name = "Başka ekipten kişiler talep detayını göremez",
            purpose = "Bir çalışanın veya başka ekibin yöneticisinin id deneyerek başkasının iznini göremediğini doğrulamak.",
            preconditions = "Koşunun paylaşılan bekleyen talebi; yıllık QA fikstürleri Çalışan B ve Yönetici B (başka ekip).",
            endpoint = "GET /api/leave-requests/{id}",
            expected = "Başka ekibin çalışanı ve yöneticisi için 403; code=ACTION_NOT_ALLOWED")
    void outsidersCannotSeeTheDetail() {
        long id = Leaves.sharedPending();

        for (QaUser outsider : List.of(QaData.memberB(), QaData.managerB())) {
            ApiRequest.get(LEAVES + "/" + id).as(outsider)
                    .step(outsider.displayName() + " (" + outsider.role() + ") detayı ister").expect(403).send()
                    .expectErrorCode("ACTION_NOT_ALLOWED");
        }
    }

    @Test
    @Scenario(id = "LR-17", category = Category.LEAVE_REQUEST, rule = "FR-18, BR-14",
            name = "Talep sahibi bekleyen talebini geri çeker",
            purpose = "FR-18, BR-14: geri çekmenin 200 döndüğünü ve bakiyenin değişmediğini doğrulamak.",
            preconditions = "LR şeridi çalışanının bekleyen 2 iş günlük yıllık izin talebi.",
            endpoint = "POST /api/leave-requests/{id}/withdraw",
            expected = "200; leave.status=WITHDRAWN; yıllık izin kullanılan günü değişmez (önce/sonra aynı)")
    void ownerWithdrawsAPendingRequest() {
        QaData.Lane lane = QaData.lane("LR");
        BigDecimal before = Leaves.usedDays(lane.user(), "ANNUAL");
        long id = Leaves.submit(lane.user(), "ANNUAL", lane.cursor().take(2));

        ApiResponse res = ApiRequest.post(LEAVES + "/" + id + "/withdraw").as(lane.user())
                .step("Talep geri çekilir").expect(200).send()
                .expectField("leave.status", "WITHDRAWN");
        BigDecimal after = Leaves.usedDays(lane.user(), "ANNUAL");
        res.expectThat("Kullanılan gün değişmedi", before, after, same(before, after));
    }

    @Test
    @Scenario(id = "LR-18", category = Category.LEAVE_REQUEST, rule = "BR-14",
            name = "Yönetici çalışanın talebini geri çekemez",
            purpose = "BR-14: yalnızca talep sahibinin geri çekebildiğini doğrulamak.",
            preconditions = "Koşunun paylaşılan bekleyen talebi; talep sahibinin yöneticisi (Yönetici A).",
            endpoint = "POST /api/leave-requests/{id}/withdraw",
            expected = "403; code=ACTION_NOT_ALLOWED; talep PENDING kalır")
    void managerCannotWithdrawSomeoneElsesRequest() {
        long id = Leaves.sharedPending();

        ApiRequest.post(LEAVES + "/" + id + "/withdraw").as(QaData.lane("LR").approver())
                .step("Yönetici geri çekmeyi dener").expect(403).send()
                .expectErrorCode("ACTION_NOT_ALLOWED");
        ApiRequest.get(LEAVES + "/" + id).as(QaData.lane("LR").user())
                .step("Talep durumu okunur").expect(200).send()
                .expectField("leave.status", "PENDING");
    }

    static List<Long> longs(List<Number> values) {
        return values.stream().map(Number::longValue).toList();
    }

    static boolean same(BigDecimal a, BigDecimal b) {
        return a != null && b != null && a.compareTo(b) == 0;
    }
}
