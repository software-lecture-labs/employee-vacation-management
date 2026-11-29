package com.dogus.vacation.application.usecase.leaverequest.mine;

import com.dogus.vacation.application.common.PageResponse;
import com.dogus.vacation.application.common.view.LeaveRequestView;

/**
 * Çalışanın talepleri, başlangıç tarihi yeniden eskiye.
 *
 * @param leaves sayfalı talep listesi
 */
public record GetMyLeavesResponse(PageResponse<LeaveRequestView> leaves) {
}
