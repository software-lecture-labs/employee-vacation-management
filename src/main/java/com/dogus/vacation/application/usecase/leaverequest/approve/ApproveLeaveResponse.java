package com.dogus.vacation.application.usecase.leaverequest.approve;

import com.dogus.vacation.application.common.view.LeaveRequestDetailView;

/**
 * @param leave onaylanan talebin güncel hali (durum, onaylayan, karar zamanı)
 */
public record ApproveLeaveResponse(LeaveRequestDetailView leave) {
}
