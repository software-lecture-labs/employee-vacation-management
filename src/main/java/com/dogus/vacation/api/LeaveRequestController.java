package com.dogus.vacation.api;

import java.net.URI;

import com.dogus.vacation.api.docs.LeaveRequestApi;
import com.dogus.vacation.application.mediator.Mediator;
import com.dogus.vacation.application.usecase.leaverequest.approve.ApproveLeaveRequest;
import com.dogus.vacation.application.usecase.leaverequest.approve.ApproveLeaveResponse;
import com.dogus.vacation.application.usecase.leaverequest.detail.GetLeaveDetailRequest;
import com.dogus.vacation.application.usecase.leaverequest.detail.GetLeaveDetailResponse;
import com.dogus.vacation.application.usecase.leaverequest.mine.GetMyLeavesRequest;
import com.dogus.vacation.application.usecase.leaverequest.mine.GetMyLeavesResponse;
import com.dogus.vacation.application.usecase.leaverequest.pending.GetPendingApprovalsRequest;
import com.dogus.vacation.application.usecase.leaverequest.pending.GetPendingApprovalsResponse;
import com.dogus.vacation.application.usecase.leaverequest.reject.RejectLeaveRequest;
import com.dogus.vacation.application.usecase.leaverequest.reject.RejectLeaveResponse;
import com.dogus.vacation.application.usecase.leaverequest.withdraw.WithdrawLeaveRequest;
import com.dogus.vacation.application.usecase.leaverequest.withdraw.WithdrawLeaveResponse;
import com.dogus.vacation.application.usecase.leaverequest.submit.SubmitLeaveRequest;
import com.dogus.vacation.application.usecase.leaverequest.submit.SubmitLeaveResponse;
import com.dogus.vacation.domain.model.enums.LeaveRequestStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * İzin talebi endpoint'leri (FR-14 ve sonrası).
 *
 * <p>Controller iş kuralı içermez: isteği Request record'una çevirir, {@link Mediator}'a
 * verir ve HTTP kodunu seçer. Doğrulama mediator'da, kurallar Handler'dadır.
 *
 * <p><b>Yetki:</b> Talep açmak ve kendi taleplerini görmek giriş yapmış her role açıktır;
 * talep sahibi token'dan alınır, gövdede gönderilmez. Bir talebin detayını kimin görebileceği
 * Handler'da kontrol edilir (sahibi, yöneticisi, onaylayıcısı, İK).
 */
@RestController
@RequestMapping("/api/leave-requests")
public class LeaveRequestController implements LeaveRequestApi {

    private final Mediator mediator;

    public LeaveRequestController(Mediator mediator) {
        this.mediator = mediator;
    }

    /** Yeni izin talebi. 201 ve yeni talebin adresi {@code Location} başlığında döner. */
    @PostMapping
    @Override
    public ResponseEntity<SubmitLeaveResponse> submit(@RequestBody SubmitLeaveRequest request) {
        SubmitLeaveResponse response = mediator.send(request);
        URI location = URI.create("/api/leave-requests/" + response.leave().id());
        return ResponseEntity.created(location).body(response);
    }

    /** Giriş yapan çalışanın kendi talepleri, sayfalı; isteğe bağlı durum filtresi. */
    @GetMapping("/mine")
    @Override
    public GetMyLeavesResponse mine(
            @RequestParam(required = false) LeaveRequestStatus status,
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return mediator.send(new GetMyLeavesRequest(status, page, size));
    }

    /**
     * Giriş yapan yönetici veya İK'nın karar vermesi gereken talepler ve iptal talepleri,
     * sayfalı. Çalışan rolü 403 alır.
     */
    @GetMapping("/pending")
    @PreAuthorize("hasAnyRole('MANAGER', 'HR')")
    @Override
    public GetPendingApprovalsResponse pending(
            @RequestParam(required = false) Integer page,
            @RequestParam(required = false) Integer size) {
        return mediator.send(new GetPendingApprovalsRequest(page, size));
    }

    /** Bir talebin ayrıntısı ve durum geçmişi. */
    @GetMapping("/{id}")
    @Override
    public GetLeaveDetailResponse detail(@PathVariable Long id) {
        return mediator.send(new GetLeaveDetailRequest(id));
    }

    /** Talep sahibi bekleyen talebini geri çeker. */
    @PostMapping("/{id}/withdraw")
    @Override
    public WithdrawLeaveResponse withdraw(@PathVariable Long id) {
        return mediator.send(new WithdrawLeaveRequest(id));
    }

    /**
     * Bekleyen talebi onaylar; günler aynı transaction'da bakiyeden düşülür (T1). Sadece
     * talebin onaylayıcısı yapabilir; kendi talebi 403.
     */
    @PostMapping("/{id}/approve")
    @PreAuthorize("hasAnyRole('MANAGER', 'HR')")
    @Override
    public ApproveLeaveResponse approve(@PathVariable Long id) {
        return mediator.send(new ApproveLeaveRequest(id));
    }

    /** Bekleyen talebi gerekçeyle reddeder; gerekçe zorunlu (BR-09). */
    @PostMapping("/{id}/reject")
    @PreAuthorize("hasAnyRole('MANAGER', 'HR')")
    @Override
    public RejectLeaveResponse reject(@PathVariable Long id, @RequestBody RejectLeaveRequest body) {
        return mediator.send(body.withId(id));
    }
}
