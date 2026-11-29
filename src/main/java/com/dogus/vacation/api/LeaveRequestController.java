package com.dogus.vacation.api;

import java.net.URI;

import com.dogus.vacation.application.mediator.Mediator;
import com.dogus.vacation.application.usecase.leaverequest.submit.SubmitLeaveRequest;
import com.dogus.vacation.application.usecase.leaverequest.submit.SubmitLeaveResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * İzin talebi endpoint'leri (FR-14 ve sonrası).
 *
 * <p>Controller iş kuralı içermez: isteği Request record'una çevirir, {@link Mediator}'a
 * verir ve HTTP kodunu seçer. Doğrulama mediator'da, kurallar Handler'dadır.
 *
 * <p><b>Yetki:</b> Talep açmak giriş yapmış her role açıktır (çalışan, yönetici, İK);
 * talep sahibi token'dan alınır, gövdede gönderilmez.
 */
@RestController
@RequestMapping("/api/leave-requests")
public class LeaveRequestController {

    private final Mediator mediator;

    public LeaveRequestController(Mediator mediator) {
        this.mediator = mediator;
    }

    /** Yeni izin talebi. 201 ve yeni talebin adresi {@code Location} başlığında döner. */
    @PostMapping
    public ResponseEntity<SubmitLeaveResponse> submit(@RequestBody SubmitLeaveRequest request) {
        SubmitLeaveResponse response = mediator.send(request);
        URI location = URI.create("/api/leave-requests/" + response.leave().id());
        return ResponseEntity.created(location).body(response);
    }
}
