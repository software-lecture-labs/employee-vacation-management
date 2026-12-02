package com.dogus.vacation.apitest.support;

import java.util.Map;

/**
 * Ekip İK'larının "onay bekleyenler" listesinde görünen QA taleplerini (yöneticisiz çalışan veya İK
 * talepleri) test sonunda karara bağlar. Yalnızca bu koşunun talebine ve yalnızca hâlâ PENDING ise
 * uygulanır; silme yapılmaz, talep gerekçeyle reddedilir.
 */
public final class Cleanup {

    private Cleanup() {
    }

    /** Talep hâlâ bekliyorsa QA İK gerekçeyle reddeder. Hata senaryonun sonucunu değiştirmez. */
    public static void rejectIfPending(QaUser hr, long leaveId) {
        if (leaveId == QaIds.MISSING_ID || !QaIds.isLeave(leaveId)) {
            return; // yalnızca bu koşunun QA talepleri; MutationGuard da aynı kuralı uygular
        }
        try {
            ApiResponse detail = ApiRequest.get("/api/leave-requests/" + leaveId).as(hr)
                    .step("Temizlik: talebin durumu okunur").setup().send();
            if (detail.status() == 200 && "PENDING".equals(detail.json().getString("leave.status"))) {
                ApiRequest.post("/api/leave-requests/" + leaveId + "/reject").as(hr)
                        .json(Map.of("reason", QaData.prefix() + " test sonu: ekip İK listesinde kalmasın"))
                        .step("Temizlik: bekleyen QA talebi reddedilir").setup().send();
            }
        } catch (RuntimeException | AssertionError ignored) {
            // Temizlik en iyi çaba ile yapılır; senaryonun asıl sonucu korunur.
        }
    }
}
