package com.dogus.vacation.application.usecase.leaverequest.detail;

import java.util.List;

import com.dogus.vacation.application.common.view.HistoryEntryView;
import com.dogus.vacation.application.common.view.LeaveRequestDetailView;

/**
 * Talebin ayrıntısı ve durum geçmişi. Çalışan, onaylayanı ve red gerekçesini buradan görür.
 *
 * @param leave   talebin ayrıntıları
 * @param history durum geçmişi, eskiden yeniye
 */
public record GetLeaveDetailResponse(LeaveRequestDetailView leave, List<HistoryEntryView> history) {

    public GetLeaveDetailResponse {
        history = List.copyOf(history);
    }
}
