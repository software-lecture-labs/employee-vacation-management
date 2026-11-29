package com.dogus.vacation.api.docs;

import static com.dogus.vacation.api.docs.ApiExamples.JSON;

import com.dogus.vacation.api.advice.ErrorResponse;
import com.dogus.vacation.application.usecase.leaverequest.approve.ApproveLeaveResponse;
import com.dogus.vacation.application.usecase.leaverequest.detail.GetLeaveDetailResponse;
import com.dogus.vacation.application.usecase.leaverequest.mine.GetMyLeavesResponse;
import com.dogus.vacation.application.usecase.leaverequest.pending.GetPendingApprovalsResponse;
import com.dogus.vacation.application.usecase.leaverequest.reject.RejectLeaveRequest;
import com.dogus.vacation.application.usecase.leaverequest.reject.RejectLeaveResponse;
import com.dogus.vacation.application.usecase.leaverequest.submit.SubmitLeaveRequest;
import com.dogus.vacation.application.usecase.leaverequest.submit.SubmitLeaveResponse;
import com.dogus.vacation.application.usecase.leaverequest.withdraw.WithdrawLeaveResponse;
import com.dogus.vacation.domain.model.enums.LeaveRequestStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.parameters.RequestBody;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;

/**
 * İzin talebi ve onay uç noktalarının Swagger açıklamaları ({@code LeaveRequestController} uygular).
 */
@Tag(name = "İzin talepleri", description = """
        Talep açma, kendi talepleri, detay ve geri çekme (her rol); onay bekleyenler, onay ve red \
        (yönetici, İK). FR-14 – FR-24, T1""")
public interface LeaveRequestApi {

    @Operation(summary = "İzin talebi aç",
            description = """
                    Talep sahibi token'dan alınır. Tarihler aynı yılda olmalı, başlangıç geçmişte olamaz, iş günü 1–30 \
                    arası olmalı. Aynı tarihlerle çakışan açık talep (bekleyen, onaylı, iptal talebinde) varsa 409; \
                    bakiyeden düşen türde kalan gün yetmezse 422 (BR-05'in ilk kontrolü; ikincisi onayda). Mazeret \
                    izninde yıllık 5 gün sınırı vardır. Talep PENDING açılır, geçmişe ilk satır yazılır. \
                    FR-14, FR-16, FR-17""",
            requestBody = @RequestBody(required = true, content = @Content(mediaType = JSON,
                    examples = @ExampleObject(name = "Yıllık izin", value = LeaveRequestExamples.SUBMIT_REQUEST))))
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Talep açıldı",
                    headers = @Header(name = "Location", description = "Yeni talebin adresi, örn. /api/leave-requests/42"),
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = SubmitLeaveResponse.class),
                            examples = @ExampleObject(name = "Açıldı", value = LeaveRequestExamples.SUBMITTED))),
            @ApiResponse(responseCode = "400", description = "Alanlardan biri geçersiz",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Tarih sırası", value = LeaveRequestExamples.SUBMIT_INVALID_DATES))),
            @ApiResponse(responseCode = "401", description = "Token yok, geçersiz veya süresi dolmuş",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Token yok", value = ApiExamples.UNAUTHORIZED))),
            @ApiResponse(responseCode = "404", description = "İzin türü yok",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Tür yok", value = LeaveRequestExamples.SUBMIT_LEAVE_TYPE_NOT_FOUND))),
            @ApiResponse(responseCode = "409", description = "Tarihler açık bir talebinizle çakışıyor",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Çakışma", value = LeaveRequestExamples.SUBMIT_OVERLAPPING))),
            @ApiResponse(responseCode = "422", description = "Bakiye yetmiyor, mazeret sınırı aşıldı, tür pasif veya çalışan pasif",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Bakiye yetmiyor", value = LeaveRequestExamples.SUBMIT_INSUFFICIENT_BALANCE)))
    })
    ResponseEntity<SubmitLeaveResponse> submit(SubmitLeaveRequest request);

    @Operation(summary = "Kendi taleplerim",
            description = """
                    Giriş yapan çalışanın talepleri, en yeni başlangıç tarihi üstte. İsteğe bağlı durum filtresi. \
                    Sayfa büyüklüğü varsayılan 20, en fazla 100 (NFR-07). FR-19""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Talepler",
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = GetMyLeavesResponse.class),
                            examples = @ExampleObject(name = "İki talep", value = LeaveRequestExamples.MY_LEAVES))),
            @ApiResponse(responseCode = "400", description = "Sayfa değerleri geçersiz",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Büyüklük > 100", value = LeaveRequestExamples.PAGE_SIZE_TOO_LARGE))),
            @ApiResponse(responseCode = "401", description = "Token yok, geçersiz veya süresi dolmuş",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Token yok", value = ApiExamples.UNAUTHORIZED)))
    })
    GetMyLeavesResponse mine(@Parameter(description = "Durum filtresi; verilmezse hepsi", example = "PENDING") LeaveRequestStatus status,
                            @Parameter(description = "Sayfa numarası, 0'dan başlar; verilmezse 0", example = "0") Integer page,
                            @Parameter(description = "Sayfa büyüklüğü, 1–100; verilmezse 20", example = "20") Integer size);

    @Operation(summary = "Onay bekleyenler (yönetici, İK)",
            description = """
                    Giriş yapan kişinin karar vermesi gereken bekleyen talepler ve iptal talepleri, başlangıcı en yakın \
                    üstte. Kim neyi görür onay kuralıyla aynıdır (BR-07): yönetici aktif olduğu sürece ekibini; İK \
                    yöneticisi olmayan veya yöneticisi pasif çalışanları ve diğer İK'ları görür; kendi talebi listeye \
                    girmez. İznine 3 gün veya daha az kalan iptal talebi `urgent: true` (BR-18). FR-20, FR-30""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Karar bekleyen işler",
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = GetPendingApprovalsResponse.class),
                            examples = @ExampleObject(name = "Acil iptal talebi ve bekleyen talep", value = LeaveRequestExamples.PENDING_APPROVALS))),
            @ApiResponse(responseCode = "400", description = "Sayfa değerleri geçersiz",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Büyüklük > 100", value = LeaveRequestExamples.PENDING_PAGE_SIZE_TOO_LARGE))),
            @ApiResponse(responseCode = "401", description = "Token yok, geçersiz veya süresi dolmuş",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Token yok", value = ApiExamples.UNAUTHORIZED))),
            @ApiResponse(responseCode = "403", description = "Çalışan rolü",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Yetki yok", value = ApiExamples.FORBIDDEN)))
    })
    GetPendingApprovalsResponse pending(@Parameter(description = "Sayfa numarası, 0'dan başlar; verilmezse 0", example = "0") Integer page,
                                        @Parameter(description = "Sayfa büyüklüğü, 1–100; verilmezse 20", example = "20") Integer size);

    @Operation(summary = "Talep detayı ve geçmişi",
            description = """
                    Talebin tüm alanları ve durum geçmişi (eskiden yeniye). Talep sahibi, yöneticisi, onaylayıcısı ve İK \
                    görebilir; diğerleri 403. FR-19""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Talep ve geçmişi",
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = GetLeaveDetailResponse.class),
                            examples = @ExampleObject(name = "Onaylı talep", value = LeaveRequestExamples.DETAIL))),
            @ApiResponse(responseCode = "401", description = "Token yok, geçersiz veya süresi dolmuş",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Token yok", value = ApiExamples.UNAUTHORIZED))),
            @ApiResponse(responseCode = "403", description = "Bu talebi görme yetkisi yok",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Yetki yok", value = LeaveRequestExamples.NOT_ALLOWED))),
            @ApiResponse(responseCode = "404", description = "İzin talebi yok",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Bulunamadı", value = LeaveRequestExamples.NOT_FOUND)))
    })
    GetLeaveDetailResponse detail(@Parameter(description = "İzin talebinin id'si", example = "42") Long id);

    @Operation(summary = "Bekleyen talebimi geri çek",
            description = """
                    Yalnızca talep sahibi ve yalnızca bekleyen talep için. Durum WITHDRAWN olur, geçmişe satır yazılır; \
                    bakiye değişmez. FR-18, BR-14""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Talep geri çekildi",
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = WithdrawLeaveResponse.class),
                            examples = @ExampleObject(name = "Geri çekildi", value = LeaveRequestExamples.WITHDRAWN))),
            @ApiResponse(responseCode = "401", description = "Token yok, geçersiz veya süresi dolmuş",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Token yok", value = ApiExamples.UNAUTHORIZED))),
            @ApiResponse(responseCode = "403", description = "Talep başkasına ait",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Sahibi değil", value = LeaveRequestExamples.NOT_ALLOWED))),
            @ApiResponse(responseCode = "404", description = "İzin talebi yok",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Bulunamadı", value = LeaveRequestExamples.NOT_FOUND))),
            @ApiResponse(responseCode = "409", description = "Talep bekleyen değil",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Onaylı", value = LeaveRequestExamples.WITHDRAW_NOT_PENDING)))
    })
    WithdrawLeaveResponse withdraw(@Parameter(description = "İzin talebinin id'si", example = "42") Long id);

    @Operation(summary = "Talebi onayla (onaylayıcı)",
            description = """
                    Talebin onaylayıcısı onaylar: çalışanın aktif yöneticisi; yöneticisi yoksa veya pasifse bir İK; İK'nın \
                    talebini başka bir İK (BR-07). Kendi talebine karar verilemez (FR-24). Durum, geçmiş satırı ve \
                    bakiye düşümü tek transaction'dadır (T1): bakiye yetmezse hepsi geri alınır ve talep PENDING kalır. \
                    Aynı talebe aynı anda iki onay gelirse ikincisi 409 alır (NFR-08). FR-21""")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Talep onaylandı, günler düşüldü",
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = ApproveLeaveResponse.class),
                            examples = @ExampleObject(name = "Onaylandı", value = LeaveRequestExamples.APPROVED))),
            @ApiResponse(responseCode = "401", description = "Token yok, geçersiz veya süresi dolmuş",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Token yok", value = ApiExamples.UNAUTHORIZED))),
            @ApiResponse(responseCode = "403", description = "Rol veya bu talep için yetki yok",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "Onaylayıcı değil", value = LeaveRequestExamples.NOT_ALLOWED),
                                    @ExampleObject(name = "Kendi talebi", value = LeaveRequestExamples.SELF_DECISION)})),
            @ApiResponse(responseCode = "404", description = "İzin talebi yok",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Bulunamadı", value = LeaveRequestExamples.NOT_FOUND))),
            @ApiResponse(responseCode = "409", description = "Talep bekleyen değil veya aynı anda başka bir işlem",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "Bekleyen değil", value = LeaveRequestExamples.APPROVE_NOT_PENDING),
                                    @ExampleObject(name = "Eşzamanlı onay", value = LeaveRequestExamples.APPROVE_CONCURRENT)})),
            @ApiResponse(responseCode = "422", description = "Onay anında bakiye yetmiyor",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Bakiye yetmiyor", value = LeaveRequestExamples.APPROVE_INSUFFICIENT_BALANCE)))
    })
    ApproveLeaveResponse approve(@Parameter(description = "İzin talebinin id'si", example = "42") Long id);

    @Operation(summary = "Talebi gerekçeyle reddet (onaylayıcı)",
            description = """
                    Karar yetkisi onaydakiyle aynıdır. Gerekçe zorunludur (BR-09) ve talebe ve geçmişe yazılır. \
                    Bakiye değişmez. FR-22, FR-24""",
            requestBody = @RequestBody(required = true, content = @Content(mediaType = JSON,
                    examples = @ExampleObject(name = "Gerekçe", value = LeaveRequestExamples.REJECT_REQUEST))))
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Talep reddedildi",
                    content = @Content(mediaType = JSON,
                            schema = @Schema(implementation = RejectLeaveResponse.class),
                            examples = @ExampleObject(name = "Reddedildi", value = LeaveRequestExamples.REJECTED))),
            @ApiResponse(responseCode = "400", description = "Gerekçe boş veya çok uzun",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Gerekçe yok", value = LeaveRequestExamples.REJECT_REASON_BLANK))),
            @ApiResponse(responseCode = "401", description = "Token yok, geçersiz veya süresi dolmuş",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Token yok", value = ApiExamples.UNAUTHORIZED))),
            @ApiResponse(responseCode = "403", description = "Rol veya bu talep için yetki yok",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = {
                                    @ExampleObject(name = "Onaylayıcı değil", value = LeaveRequestExamples.NOT_ALLOWED),
                                    @ExampleObject(name = "Kendi talebi", value = LeaveRequestExamples.SELF_DECISION)})),
            @ApiResponse(responseCode = "404", description = "İzin talebi yok",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Bulunamadı", value = LeaveRequestExamples.NOT_FOUND))),
            @ApiResponse(responseCode = "409", description = "Talep bekleyen değil",
                    content = @Content(mediaType = JSON, schema = @Schema(implementation = ErrorResponse.class),
                            examples = @ExampleObject(name = "Onaylı", value = LeaveRequestExamples.REJECT_NOT_PENDING)))
    })
    RejectLeaveResponse reject(@Parameter(description = "İzin talebinin id'si", example = "42") Long id, RejectLeaveRequest request);
}
