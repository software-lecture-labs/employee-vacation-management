package com.dogus.vacation.apitest.support;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * İzin akışının hazırlık adımları: talep açma, onaylama ve bakiye okuma. Hepsi gerçek API çağrısıdır ve
 * hazırlık ({@code setup}) olarak işaretlenir; beklenen kod gelmezse senaryo FAIL değil BLOCKED olur.
 * Senaryonun asıl isteği test sınıfında doğrudan {@link ApiRequest} ile yazılır.
 */
public final class Leaves {

    private static Long sharedPendingId;

    private Leaves() {
    }

    /** Talep gövdesi; açıklama alanı koşu önekini taşır. */
    public static Map<String, Object> body(String typeCode, Dates.Range range, String note) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("leaveTypeId", QaData.leaveTypeId(typeCode));
        body.put("startDate", range.start().toString());
        body.put("endDate", range.end().toString());
        body.put("reason", QaData.prefix() + " " + note);
        return body;
    }

    /** Hazırlık: talep açar (201 beklenir), kaydı deftere yazar ve id'yi döner. */
    public static long submit(QaUser owner, String typeCode, Dates.Range range) {
        long id = ApiRequest.post("/api/leave-requests").as(owner)
                .json(body(typeCode, range, "hazırlık talebi"))
                .step("Hazırlık: " + owner.displayName() + " " + typeCode + " talebi açar (" + range + ")")
                .setup().expect(201).send()
                .id("leave.id");
        recordLeave(id, owner, typeCode, range);
        return id;
    }

    /** Asıl istekle oluşturulan talebi deftere yazar. */
    public static void recordLeave(long id, QaUser owner, String typeCode, Dates.Range range) {
        QaIds.leave(id);
        RunRegistry.recordCreated("İzin talebi", id, typeCode + " " + range + " — " + owner.displayName());
    }

    /** Hazırlık: onaylayıcı talebi onaylar (200 beklenir). */
    public static void approve(QaUser approver, long leaveId) {
        ApiRequest.post("/api/leave-requests/" + leaveId + "/approve").as(approver)
                .step("Hazırlık: " + approver.displayName() + " talebi onaylar").setup().expect(200).send();
    }

    /** Hazırlık: talep sahibi onaylı izni için iptal talebi açar (200 beklenir). */
    public static void requestCancellation(QaUser owner, long leaveId) {
        ApiRequest.post("/api/leave-requests/" + leaveId + "/cancel-request").as(owner)
                .json(Map.of("reason", QaData.prefix() + " plan değişti"))
                .step("Hazırlık: talep sahibi iptal talebi açar").setup().expect(200).send();
    }

    /** Hazırlık: talep açılır ve onaylanır; onaylı iznin id'si döner. */
    public static long approved(QaUser owner, QaUser approver, String typeCode, Dates.Range range) {
        long id = submit(owner, typeCode, range);
        approve(approver, id);
        return id;
    }

    /**
     * "LR" şeridinde bekleyen, koşu boyunca paylaşılan tek talep. Yalnızca başarı yolunda talebi değiştirmeyen
     * senaryolar kullanır (detay görüntüleme, yetkisiz onay/geri çekme denemeleri). Her kullanımda hâlâ PENDING
     * olduğu doğrulanır; değilse (ör. bir yetki hatası durumu değiştirdiyse) yenisi açılır.
     */
    public static synchronized long sharedPending() {
        QaData.Lane lane = QaData.lane("LR");
        if (sharedPendingId != null) {
            ApiResponse res = ApiRequest.get("/api/leave-requests/" + sharedPendingId).as(lane.user())
                    .step("Hazırlık: paylaşılan talebin hâlâ beklediği doğrulanır").setup().expect(200).send();
            if ("PENDING".equals(res.json().getString("leave.status"))) {
                return sharedPendingId;
            }
        }
        sharedPendingId = submit(lane.user(), "ANNUAL", lane.cursor().take(1));
        return sharedPendingId;
    }


    /** Hazırlık: kullanıcının bu yılki bakiyesinde bir türün kullanılan günü. */
    public static BigDecimal usedDays(QaUser user, String typeCode) {
        return balanceField(user, typeCode, "usedDays");
    }

    public static BigDecimal remainingDays(QaUser user, String typeCode) {
        return balanceField(user, typeCode, "remainingDays");
    }

    private static BigDecimal balanceField(QaUser user, String typeCode, String field) {
        ApiResponse res = ApiRequest.get("/api/leave-balances/mine").as(user)
                .step("Hazırlık: " + user.displayName() + " bakiyesi okunur").setup().expect(200).send();
        return res.number("balances.find { it.leaveType.code == '" + typeCode + "' }." + field);
    }
}
