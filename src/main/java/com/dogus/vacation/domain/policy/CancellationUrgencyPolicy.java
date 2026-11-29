package com.dogus.vacation.domain.policy;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.domain.model.enums.LeaveRequestStatus;
import org.springframework.stereotype.Component;

/**
 * İptal talebinin acil olup olmadığına karar verir (FR-30, BR-18): iznin başlamasına
 * {@value #URGENT_DAYS} gün veya daha az kalmışsa acildir. Başlangıç günü gelince talep gece
 * görevinde sonuçsuz olur; acil bayrağı onaylayıcıyı bundan önce uyarır.
 */
@Component
public class CancellationUrgencyPolicy {

    /** Bu kadar gün veya daha az kalmışsa acil. */
    static final int URGENT_DAYS = 3;

    /**
     * @param leave talep
     * @param today bugünün tarihi ({@code Clock}'tan)
     * @return iptal talebinde olan ve başlamasına en fazla 3 gün kalan izinse {@code true}
     */
    public boolean isUrgent(LeaveRequest leave, LocalDate today) {
        if (leave.getStatus() != LeaveRequestStatus.CANCEL_REQUESTED) {
            return false;
        }
        long daysLeft = ChronoUnit.DAYS.between(today, leave.getStartDate());
        return daysLeft >= 0 && daysLeft <= URGENT_DAYS;
    }
}
