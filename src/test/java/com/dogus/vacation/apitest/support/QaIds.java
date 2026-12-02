package com.dogus.vacation.apitest.support;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Bu koşuda bilinen QA kayıtlarının id'leri: test kullanıcıları (kalıcı fikstürler dahil), QA izin talepleri,
 * QA izin türleri ve QA departmanları. {@link MutationGuard} değiştirici istekleri yalnızca bu id'lere izin verir.
 */
public final class QaIds {

    /** Olmayan kayıt id'si; yetki testlerinde zararsız hedef olarak kullanılır. */
    public static final long MISSING_ID = 999_999_999L;

    private static final Set<Long> EMPLOYEES = ConcurrentHashMap.newKeySet();
    private static final Set<Long> LEAVES = ConcurrentHashMap.newKeySet();
    private static final Set<Long> LEAVE_TYPES = ConcurrentHashMap.newKeySet();
    private static final Set<Long> DEPARTMENTS = ConcurrentHashMap.newKeySet();

    private QaIds() {
    }

    public static void employee(long id) { EMPLOYEES.add(id); }
    public static void leave(long id) { LEAVES.add(id); }
    public static void leaveType(long id) { LEAVE_TYPES.add(id); }
    public static void department(long id) { DEPARTMENTS.add(id); }

    static boolean isEmployee(long id) { return id == MISSING_ID || EMPLOYEES.contains(id); }
    static boolean isLeave(long id) { return id == MISSING_ID || LEAVES.contains(id); }
    static boolean isLeaveType(long id) { return id == MISSING_ID || LEAVE_TYPES.contains(id); }
    static boolean isDepartment(long id) { return id == MISSING_ID || DEPARTMENTS.contains(id); }
}
