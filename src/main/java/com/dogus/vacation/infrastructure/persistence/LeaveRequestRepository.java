package com.dogus.vacation.infrastructure.persistence;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.LeaveRequest;
import com.dogus.vacation.domain.model.LeaveType;
import com.dogus.vacation.domain.model.enums.LeaveRequestStatus;
import com.dogus.vacation.domain.model.enums.Role;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * {@code leave_requests} tablosu için Spring Data repository'si.
 *
 * <p>Temel kaydetme, bulma ve listeleme metotları {@link JpaRepository}'den gelir;
 * özel sorgular onları kullanan use case ile birlikte eklenir.
 */
public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    /**
     * Çalışanın verilen aralıkla en az bir gün kesişen ve durumu verilenlerden biri olan
     * talebi var mı (FR-17). İki aralık, biri diğeri bitmeden başlıyorsa kesişir.
     */
    default boolean existsOverlapping(Employee employee, LocalDate startDate, LocalDate endDate,
                                      Collection<LeaveRequestStatus> statuses) {
        return existsByEmployeeAndStatusInAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                employee, statuses, endDate, startDate);
    }

    /** {@link #existsOverlapping}'in Spring Data sorgusu; doğrudan çağırmayın. */
    boolean existsByEmployeeAndStatusInAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
            Employee employee, Collection<LeaveRequestStatus> statuses, LocalDate endDate, LocalDate startDate);

    /**
     * Gece görevinin işleyeceği talepler (FR-31): verilen durumda olup başlangıcı en geç
     * {@code today} olanların id'leri, başlangıca göre sıralı. Sadece id döner; her talep
     * ayrı transaction'da yeniden okunur (T5).
     */
    @Query("""
            select lr.id from LeaveRequest lr
            where lr.status = :status and lr.startDate <= :today
            order by lr.startDate, lr.id""")
    List<Long> findIdsByStatusStartingOnOrBefore(@Param("status") LeaveRequestStatus status,
                                                 @Param("today") LocalDate today);

    /**
     * Çalışanın bir izin türünde, başlangıcı verilen aralıkta olan ve durumu verilenlerden biri
     * olan taleplerinin iş günü toplamı (BR-04 yıllık sınır kontrolü). Talep yoksa 0.
     */
    @Query("""
            select coalesce(sum(lr.workingDays), 0) from LeaveRequest lr
            where lr.employee = :employee and lr.leaveType = :leaveType
              and lr.status in :statuses
              and lr.startDate between :from and :to""")
    BigDecimal sumWorkingDays(@Param("employee") Employee employee,
                              @Param("leaveType") LeaveType leaveType,
                              @Param("statuses") Collection<LeaveRequestStatus> statuses,
                              @Param("from") LocalDate from,
                              @Param("to") LocalDate to);

    /**
     * Çalışanın talepleri, sayfalı (FR-19). Çalışan ve izin türü aynı sorguda gelir; listede
     * her satır için ayrı sorgu (N+1) atılmaz.
     */
    @EntityGraph(attributePaths = {"employee", "leaveType"})
    Page<LeaveRequest> findByEmployee(Employee employee, Pageable pageable);

    /** {@link #findByEmployee} ile aynı, sadece verilen durumdakiler. */
    @EntityGraph(attributePaths = {"employee", "leaveType"})
    Page<LeaveRequest> findByEmployeeAndStatus(Employee employee, LeaveRequestStatus status, Pageable pageable);

    /**
     * Verilen kişinin karar verebileceği talepler (FR-20). {@code ApproverResolver}'daki kuralın
     * sorgu hâli (BR-07):
     * <ul>
     *   <li>İK olmayan çalışanın talebi → onun aktif yöneticisi.</li>
     *   <li>Yöneticisi olmayan veya yöneticisi pasif çalışanın talebi → herhangi bir İK.</li>
     *   <li>İK'nın talebi → kendisi dışındaki herhangi bir İK.</li>
     * </ul>
     * Çalışan ve izin türü aynı sorguda gelir.
     */
    @EntityGraph(attributePaths = {"employee", "leaveType"})
    @Query("""
            select lr from LeaveRequest lr join lr.employee e left join e.manager m
            where lr.status in :statuses and (
                (m = :actor and m.active = true and e.role <> :hrRole)
                or (:actorIsHr = true and (
                    (e.role = :hrRole and e <> :actor)
                    or (e.role <> :hrRole and (m is null or m.active = false)))))""")
    Page<LeaveRequest> findDecidableBy(@Param("actor") Employee actor,
                                       @Param("actorIsHr") boolean actorIsHr,
                                       @Param("hrRole") Role hrRole,
                                       @Param("statuses") Collection<LeaveRequestStatus> statuses,
                                       Pageable pageable);
}
