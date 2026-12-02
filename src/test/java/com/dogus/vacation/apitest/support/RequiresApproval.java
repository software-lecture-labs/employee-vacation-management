package com.dogus.vacation.apitest.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.extension.ExtendWith;

/**
 * Mevcut verileri etkileyebilen veya geri alınamayan bir senaryo. Kullanıcı açıkça onay verip koşuyu
 * {@code -D<property>=true} ile başlatmadıkça senaryo çalışmaz ve raporda BLOCKED görünür. BLOCKED
 * senaryolar çalıştırılmamış sayılır; başarı oranına girmez.
 *
 * <pre>{@code
 * @RequiresApproval(property = "api.allow.accrual",
 *         reason = "Yıllık hak ediş bütün aktif çalışanlara bakiye açar ve geri alınamaz.")
 * }</pre>
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@ExtendWith(ApprovalGateCondition.class)
public @interface RequiresApproval {

    /** Senaryoyu etkinleştiren sistem özelliği, ör. {@code api.allow.accrual}. */
    String property();

    /** Onay gerekçesi; raporda BLOCKED nedeni olarak görünür. */
    String reason();
}
