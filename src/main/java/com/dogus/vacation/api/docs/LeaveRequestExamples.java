package com.dogus.vacation.api.docs;

/**
 * İzin talebi ve onay uç noktalarının Swagger örnekleri (FR-14 – FR-24).
 *
 * <p>{@link ApiExamples} ile aynı kurallar: alan adları Response record'larıyla, hata
 * mesajları kodun döndürdüğü metinlerle aynıdır; {@code OpenApiDocumentationTest} örneklerin
 * alanlarını record'larla karşılaştırır. Ortak 401 ve 403 örnekleri {@link ApiExamples}'tadır.
 */
public final class LeaveRequestExamples {

    private LeaveRequestExamples() {
    }

    // ---- istek gövdeleri ----

    public static final String SUBMIT_REQUEST = """
            {"leaveTypeId": 1, "startDate": "2026-12-14", "endDate": "2026-12-16",
             "reason": "Aile ziyareti"}
            """;

    public static final String REJECT_REQUEST = """
            {"reason": "Ekip o hafta yoğun; bir sonraki haftayı öneriyorum"}
            """;

    // ---- başarılı cevaplar ----

    public static final String SUBMITTED = """
            {"leave": {"id": 42, "employee": {"id": 5, "fullName": "Ayşe Demir"}, "leaveType": {"id": 1, "code": "ANNUAL", "name": "Yıllık izin"},
             "startDate": "2026-12-14", "endDate": "2026-12-16", "workingDays": 3.0,
             "reason": "Aile ziyareti", "status": "PENDING", "approver": null, "decisionNote": null,
             "decidedAt": null, "cancelRequestReason": null, "cancelRequestedAt": null,
             "cancelledBy": null, "cancelReason": null, "cancelledAt": null}}
            """;

    public static final String MY_LEAVES = """
            {"leaves": {"content": [
               {"id": 42, "employee": {"id": 5, "fullName": "Ayşe Demir"}, "leaveType": {"id": 1, "code": "ANNUAL", "name": "Yıllık izin"}, "startDate": "2026-12-14",
                "endDate": "2026-12-16", "workingDays": 3.0, "status": "PENDING"},
               {"id": 17, "employee": {"id": 5, "fullName": "Ayşe Demir"}, "leaveType": {"id": 1, "code": "ANNUAL", "name": "Yıllık izin"}, "startDate": "2026-08-03",
                "endDate": "2026-08-07", "workingDays": 5.0, "status": "APPROVED"}],
             "page": 0, "size": 20, "totalElements": 2, "totalPages": 1}}
            """;

    public static final String PENDING_APPROVALS = """
            {"items": {"content": [
               {"kind": "CANCELLATION_REQUEST",
                "leave": {"id": 31, "employee": {"id": 5, "fullName": "Ayşe Demir"}, "leaveType": {"id": 1, "code": "ANNUAL", "name": "Yıllık izin"}, "startDate": "2026-12-01",
                          "endDate": "2026-12-02", "workingDays": 2.0, "status": "CANCEL_REQUESTED"},
                "cancelRequestReason": "Planlarım değişti", "urgent": true},
               {"kind": "LEAVE_REQUEST",
                "leave": {"id": 42, "employee": {"id": 5, "fullName": "Ayşe Demir"}, "leaveType": {"id": 1, "code": "ANNUAL", "name": "Yıllık izin"}, "startDate": "2026-12-14",
                          "endDate": "2026-12-16", "workingDays": 3.0, "status": "PENDING"},
                "cancelRequestReason": null, "urgent": false}],
             "page": 0, "size": 20, "totalElements": 2, "totalPages": 1}}
            """;

    public static final String DETAIL = """
            {"leave": {"id": 42, "employee": {"id": 5, "fullName": "Ayşe Demir"}, "leaveType": {"id": 1, "code": "ANNUAL", "name": "Yıllık izin"},
             "startDate": "2026-12-14", "endDate": "2026-12-16", "workingDays": 3.0,
             "reason": "Aile ziyareti", "status": "APPROVED", "approver": {"id": 3, "fullName": "Ahmet Yılmaz"}, "decisionNote": null,
             "decidedAt": "2026-11-30T09:12:00+03:00", "cancelRequestReason": null, "cancelRequestedAt": null,
             "cancelledBy": null, "cancelReason": null, "cancelledAt": null},
             "history": [
               {"id": 101, "occurredAt": "2026-11-29T16:40:00+03:00", "leaveRequestId": 42, "employee": {"id": 5, "fullName": "Ayşe Demir"},
                "departmentName": "Yazılım", "leaveType": {"id": 1, "code": "ANNUAL", "name": "Yıllık izin"}, "startDate": "2026-12-14", "endDate": "2026-12-16",
                "fromStatus": null, "toStatus": "PENDING", "actor": {"id": 5, "fullName": "Ayşe Demir"}, "note": null},
               {"id": 108, "occurredAt": "2026-11-30T09:12:00+03:00", "leaveRequestId": 42, "employee": {"id": 5, "fullName": "Ayşe Demir"},
                "departmentName": "Yazılım", "leaveType": {"id": 1, "code": "ANNUAL", "name": "Yıllık izin"}, "startDate": "2026-12-14", "endDate": "2026-12-16",
                "fromStatus": "PENDING", "toStatus": "APPROVED", "actor": {"id": 3, "fullName": "Ahmet Yılmaz"}, "note": null}]}
            """;

    public static final String WITHDRAWN = """
            {"leave": {"id": 42, "employee": {"id": 5, "fullName": "Ayşe Demir"}, "leaveType": {"id": 1, "code": "ANNUAL", "name": "Yıllık izin"},
             "startDate": "2026-12-14", "endDate": "2026-12-16", "workingDays": 3.0,
             "reason": "Aile ziyareti", "status": "WITHDRAWN", "approver": null, "decisionNote": null,
             "decidedAt": null, "cancelRequestReason": null, "cancelRequestedAt": null,
             "cancelledBy": null, "cancelReason": null, "cancelledAt": null}}
            """;

    public static final String APPROVED = """
            {"leave": {"id": 42, "employee": {"id": 5, "fullName": "Ayşe Demir"}, "leaveType": {"id": 1, "code": "ANNUAL", "name": "Yıllık izin"},
             "startDate": "2026-12-14", "endDate": "2026-12-16", "workingDays": 3.0,
             "reason": "Aile ziyareti", "status": "APPROVED", "approver": {"id": 3, "fullName": "Ahmet Yılmaz"}, "decisionNote": null,
             "decidedAt": "2026-11-30T09:12:00+03:00", "cancelRequestReason": null, "cancelRequestedAt": null,
             "cancelledBy": null, "cancelReason": null, "cancelledAt": null}}
            """;

    public static final String REJECTED = """
            {"leave": {"id": 42, "employee": {"id": 5, "fullName": "Ayşe Demir"}, "leaveType": {"id": 1, "code": "ANNUAL", "name": "Yıllık izin"},
             "startDate": "2026-12-14", "endDate": "2026-12-16", "workingDays": 3.0,
             "reason": "Aile ziyareti", "status": "REJECTED", "approver": {"id": 3, "fullName": "Ahmet Yılmaz"},
             "decisionNote": "Ekip o hafta yoğun; bir sonraki haftayı öneriyorum",
             "decidedAt": "2026-11-30T09:12:00+03:00", "cancelRequestReason": null, "cancelRequestedAt": null,
             "cancelledBy": null, "cancelReason": null, "cancelledAt": null}}
            """;

    // ---- hatalar ----

    public static final String SUBMIT_INVALID_DATES = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 400, "code": "VALIDATION_FAILED",
             "message": "İstek geçersiz.", "path": "/api/leave-requests",
             "fieldErrors": [{"field": "endDate", "message": "Bitiş tarihi başlangıç tarihinden önce olamaz."}]}
            """;

    public static final String SUBMIT_LEAVE_TYPE_NOT_FOUND = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 404, "code": "LEAVE_TYPE_NOT_FOUND",
             "message": "İzin türü bulunamadı.", "path": "/api/leave-requests", "fieldErrors": []}
            """;

    public static final String SUBMIT_OVERLAPPING = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 409, "code": "OVERLAPPING_LEAVE_REQUEST",
             "message": "Bu tarihlerle çakışan bir izin talebiniz var.", "path": "/api/leave-requests",
             "fieldErrors": []}
            """;

    public static final String SUBMIT_INSUFFICIENT_BALANCE = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 422, "code": "INSUFFICIENT_BALANCE",
             "message": "Yetersiz izin bakiyesi: talep 3 gün, kalan 2 gün.", "path": "/api/leave-requests",
             "fieldErrors": []}
            """;

    public static final String PAGE_SIZE_TOO_LARGE = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 400, "code": "VALIDATION_FAILED",
             "message": "İstek geçersiz.", "path": "/api/leave-requests/mine",
             "fieldErrors": [{"field": "size", "message": "Sayfa büyüklüğü en fazla 100 olabilir."}]}
            """;

    public static final String PENDING_PAGE_SIZE_TOO_LARGE = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 400, "code": "VALIDATION_FAILED",
             "message": "İstek geçersiz.", "path": "/api/leave-requests/pending",
             "fieldErrors": [{"field": "size", "message": "Sayfa büyüklüğü en fazla 100 olabilir."}]}
            """;

    public static final String NOT_FOUND = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 404, "code": "LEAVE_REQUEST_NOT_FOUND",
             "message": "İzin talebi bulunamadı.", "path": "/api/leave-requests/42", "fieldErrors": []}
            """;

    public static final String NOT_ALLOWED = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 403, "code": "ACTION_NOT_ALLOWED",
             "message": "Bu işlem için yetkiniz yok.", "path": "/api/leave-requests/42", "fieldErrors": []}
            """;

    public static final String WITHDRAW_NOT_PENDING = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 409, "code": "INVALID_STATUS_TRANSITION",
             "message": "Talep 'Onaylandı' durumundayken geri çekilemez.",
             "path": "/api/leave-requests/42/withdraw", "fieldErrors": []}
            """;

    public static final String SELF_DECISION = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 403, "code": "SELF_APPROVAL_NOT_ALLOWED",
             "message": "Kendi talebiniz üzerinde karar veremezsiniz.",
             "path": "/api/leave-requests/42/approve", "fieldErrors": []}
            """;

    public static final String APPROVE_NOT_PENDING = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 409, "code": "INVALID_STATUS_TRANSITION",
             "message": "Talep 'Reddedildi' durumundayken onaylanamaz.",
             "path": "/api/leave-requests/42/approve", "fieldErrors": []}
            """;

    public static final String APPROVE_CONCURRENT = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 409, "code": "CONCURRENT_UPDATE",
             "message": "Kayıt aynı anda başka bir işlemle değişti; lütfen tekrar deneyin.",
             "path": "/api/leave-requests/42/approve", "fieldErrors": []}
            """;

    public static final String APPROVE_INSUFFICIENT_BALANCE = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 422, "code": "INSUFFICIENT_BALANCE",
             "message": "Yetersiz izin bakiyesi: talep 3 gün, kalan 2 gün.",
             "path": "/api/leave-requests/42/approve", "fieldErrors": []}
            """;

    public static final String REJECT_REASON_BLANK = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 400, "code": "VALIDATION_FAILED",
             "message": "İstek geçersiz.", "path": "/api/leave-requests/42/reject",
             "fieldErrors": [{"field": "reason", "message": "Red gerekçesi zorunlu."}]}
            """;

    public static final String REJECT_NOT_PENDING = """
            {"timestamp": "2026-11-29T10:15:30+03:00", "status": 409, "code": "INVALID_STATUS_TRANSITION",
             "message": "Talep 'Onaylandı' durumundayken reddedilemez.",
             "path": "/api/leave-requests/42/reject", "fieldErrors": []}
            """;
}
