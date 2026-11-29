package com.dogus.vacation.application.usecase.leaverequest.withdraw;

import com.dogus.vacation.application.common.view.LeaveRequestDetailView;

/**
 * Geri çekilen talebin ayrıntısı; durum {@code WITHDRAWN}.
 *
 * @param leave geri çekilen talep
 */
public record WithdrawLeaveResponse(LeaveRequestDetailView leave) {
}
