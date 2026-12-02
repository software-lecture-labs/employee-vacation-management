package com.dogus.vacation.apitest.support;

import java.util.ArrayList;
import java.util.List;

/**
 * Bir senaryoda birden çok isteğin hepsini dener; biri tutmasa da diğerlerini göndermeye devam eder ve
 * sonunda bütün farkları tek bir {@link AssertionError} olarak bildirir. Yetki matrisi gibi aynı
 * kuralın çok sayıda endpoint'te denendiği senaryolar için.
 *
 * <pre>{@code
 * SoftChecks soft = new SoftChecks();
 * soft.check("POST /api/departments", () -> ApiRequest.post(...).expect(403).send().expectErrorCode(...));
 * soft.assertAll();
 * }</pre>
 */
public final class SoftChecks {

    private final List<String> failures = new ArrayList<>();
    private int attempted;

    public void check(String label, Runnable probe) {
        attempted++;
        try {
            probe.run();
        } catch (AssertionError e) {
            failures.add(label + " → " + e.getMessage());
        }
    }

    public void assertAll() {
        if (!failures.isEmpty()) {
            throw new AssertionError(failures.size() + "/" + attempted + " kontrol tutmadı: "
                    + String.join(" | ", failures));
        }
    }
}
