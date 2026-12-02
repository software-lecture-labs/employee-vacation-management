package com.dogus.vacation.apitest.support;

import java.lang.reflect.AnnotatedElement;

import org.junit.jupiter.api.extension.ConditionEvaluationResult;
import org.junit.jupiter.api.extension.ExecutionCondition;
import org.junit.jupiter.api.extension.ExtensionContext;

/**
 * {@link RequiresApproval} ve {@link RequiresSecondQaHr} senaryolarını, ilgili sistem özelliği
 * {@code true} değilse çalıştırmaz. Devre dışı kalan senaryo {@link ApiScenarioExtension} tarafından
 * gerekçesiyle BLOCKED raporlanır.
 */
public final class ApprovalGateCondition implements ExecutionCondition {

    @Override
    public ConditionEvaluationResult evaluateExecutionCondition(ExtensionContext context) {
        AnnotatedElement element = context.getElement().orElse(null);
        if (element == null) {
            return ConditionEvaluationResult.enabled("Sınıf düzeyi");
        }
        RequiresApproval approval = element.getAnnotation(RequiresApproval.class);
        if (approval != null && !Boolean.getBoolean(approval.property())) {
            return ConditionEvaluationResult.disabled("Onay bekliyor (çalıştırılmadı): " + approval.reason()
                    + " Onay verilirse -D" + approval.property() + "=true ile çalışır.");
        }
        RequiresSecondQaHr secondHr = element.getAnnotation(RequiresSecondQaHr.class);
        if (secondHr != null && !Boolean.getBoolean(RequiresSecondQaHr.PROPERTY)) {
            return ConditionEvaluationResult.disabled("İkinci QA İK hesabı onaylanmadı (çalıştırılmadı): "
                    + secondHr.reason() + " Onay verilirse -D" + RequiresSecondQaHr.PROPERTY
                    + "=true ve QA_SECOND_HR_PASSWORD ile çalışır.");
        }
        return ConditionEvaluationResult.enabled("Kapı açık");
    }
}
