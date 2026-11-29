package com.dogus.vacation.application.usecase.leaverequest.pending;

import com.dogus.vacation.application.common.PageResponse;
import com.dogus.vacation.application.common.view.PendingApprovalView;

/**
 * Karar bekleyen izin talepleri ve iptal talepleri; başlangıç tarihi en yakın olan üstte.
 *
 * @param items sayfalı liste
 */
public record GetPendingApprovalsResponse(PageResponse<PendingApprovalView> items) {
}
