package com.dogus.vacation.apitest.support;

import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Son savunma hattı: veri değiştiren her istek ağa çıkmadan önce denetlenir. Yalnızca QA kayıtlarına
 * (bkz. {@link QaIds}), QA önekli yeni kayıtlara veya zararsız hedeflere ({@link QaIds#MISSING_ID}, geçersiz yıl)
 * yazılabilir. Kural dışı istek gönderilmez; senaryo gerekçesiyle BLOCKED olur. Okuma (GET) ve giriş serbesttir.
 */
public final class MutationGuard {

    private static final Pattern EMPLOYEE_ID = Pattern.compile("^/api/employees/(\\d+)(/deactivate)?$");
    private static final Pattern DEPARTMENT_ID = Pattern.compile("^/api/departments/(\\d+)$");
    private static final Pattern LEAVE_TYPE_ID = Pattern.compile("^/api/leave-types/(\\d+)$");
    private static final Pattern LEAVE_ACTION = Pattern.compile("^/api/leave-requests/(\\d+)/.+$");

    private MutationGuard() {
    }

    /**
     * @return engelleme nedeni; istek izinliyse boş
     */
    static Optional<String> check(String method, String path, Map<String, Object> query, String body, boolean qaCaller) {
        if ("GET".equals(method) || "/api/auth/login".equals(path)) {
            return Optional.empty();
        }
        String json = body == null ? "" : body;
        Matcher m;
        if ("POST".equals(method) && "/api/employees".equals(path)) {
            return allowIf(json.toLowerCase(java.util.Locale.ROOT).contains(QaData.EMAIL_DOMAIN),
                    "yeni çalışanın e-postası QA alan adında değil");
        }
        if ((m = EMPLOYEE_ID.matcher(path)).matches()) {
            return allowIf(QaIds.isEmployee(Long.parseLong(m.group(1))), "çalışan #" + m.group(1) + " bir QA kaydı değil");
        }
        if ("POST".equals(method) && "/api/departments".equals(path)) {
            return allowIf(json.contains("\"name\":\"QA") || json.contains("\"name\":\"\""),
                    "departman adı QA önekiyle başlamıyor");
        }
        if ((m = DEPARTMENT_ID.matcher(path)).matches()) {
            return allowIf(QaIds.isDepartment(Long.parseLong(m.group(1))), "departman #" + m.group(1) + " bir QA kaydı değil");
        }
        if ("POST".equals(method) && "/api/leave-types".equals(path)) {
            return allowIf(json.contains("\"name\":\"QA"), "izin türü adı QA önekiyle başlamıyor");
        }
        if ((m = LEAVE_TYPE_ID.matcher(path)).matches()) {
            return allowIf(QaIds.isLeaveType(Long.parseLong(m.group(1))), "izin türü #" + m.group(1) + " bir QA kaydı değil");
        }
        if ("POST".equals(method) && "/api/leave-requests".equals(path)) {
            return allowIf(qaCaller, "talep QA kullanıcısı adına gönderilmiyor");
        }
        if ((m = LEAVE_ACTION.matcher(path)).matches()) {
            return allowIf(QaIds.isLeave(Long.parseLong(m.group(1))), "izin talebi #" + m.group(1) + " bir QA kaydı değil");
        }
        if ("PUT".equals(method) && "/api/me/password".equals(path)) {
            return allowIf(qaCaller, "şifre değişikliği QA kullanıcısı adına değil");
        }
        if ("/api/leave-balances/accruals".equals(path)) {
            return allowIf(isProbeYear(query.get("year")) || Boolean.getBoolean("api.allow.accrual"),
                    "yıllık hak ediş onay kapısı kapalı (-Dapi.allow.accrual)");
        }
        if ("/api/leave-balances/carry-overs".equals(path)) {
            return allowIf(isProbeYear(query.get("fromYear")) || Boolean.getBoolean("api.allow.carryOver"),
                    "devir onay kapısı kapalı (-Dapi.allow.carryOver)");
        }
        return Optional.of("tanımsız değiştirici istek: " + method + " " + path);
    }

    /** Doğrulamada reddedilecek, veri değiştiremeyecek yıl (yetki testlerindeki zararsız hedef). */
    private static boolean isProbeYear(Object year) {
        return year != null && "1900".equals(String.valueOf(year));
    }

    private static Optional<String> allowIf(boolean allowed, String reason) {
        return allowed ? Optional.empty() : Optional.of(reason);
    }
}
