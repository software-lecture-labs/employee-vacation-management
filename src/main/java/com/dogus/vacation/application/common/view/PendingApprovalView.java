package com.dogus.vacation.application.common.view;

/**
 * Onaylayıcının karar vermesi gereken bir iş: ya yeni bir izin talebi ya da onaylı bir izin
 * için açılmış iptal talebi (FR-20, FR-30).
 *
 * @param kind                hangi karar bekleniyor
 * @param leave               talebin özeti
 * @param cancelRequestReason iptal talebinin gerekçesi; izin talebiyse {@code null}
 * @param urgent              iptal talebi ve izne en fazla 3 gün kaldıysa {@code true}
 */
public record PendingApprovalView(
        Kind kind,
        LeaveRequestView leave,
        String cancelRequestReason,
        boolean urgent) {

    /** Bekleyen kararın türü. */
    public enum Kind {
        /** Bekleyen izin talebi: onay veya red. */
        LEAVE_REQUEST,
        /** Onaylı izin için iptal talebi: kabul veya red. */
        CANCELLATION_REQUEST
    }
}
