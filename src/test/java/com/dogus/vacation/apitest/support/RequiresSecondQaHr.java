package com.dogus.vacation.apitest.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.junit.jupiter.api.extension.ExtendWith;

/**
 * İkinci bir QA İK hesabı gerektiren senaryo (ör. bir İK'nın talebine başka bir İK'nın karar vermesi).
 * İkinci QA İK onaylanana kadar senaryo çalışmaz ve BLOCKED raporlanır; diğer testleri etkilemez.
 *
 * <p>Etkinleştirmek için: {@code -Dapi.secondHr=true} ve {@code .env}'de {@code QA_SECOND_HR_PASSWORD}.
 * Hesap ilk kullanımda QA operatör tarafından bir kez oluşturulur, sonraki koşularda yeniden kullanılır
 * ({@link QaData#secondHr()}).
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@ExtendWith(ApprovalGateCondition.class)
public @interface RequiresSecondQaHr {

    String PROPERTY = "api.secondHr";

    /** Neden ikinci İK gerektiği; raporda BLOCKED nedeni olarak görünür. */
    String reason();
}
