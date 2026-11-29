package com.dogus.vacation.application.usecase.leaverequest.reject;

import com.dogus.vacation.application.common.view.LeaveRequestDetailView;

/**
 * @param leave reddedilen talebin güncel hali (durum, reddeden, gerekçe)
 */
public record RejectLeaveResponse(LeaveRequestDetailView leave) {
}
