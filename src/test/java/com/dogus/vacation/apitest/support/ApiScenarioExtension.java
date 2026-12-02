package com.dogus.vacation.apitest.support;

import java.lang.reflect.Method;
import java.util.Optional;

import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestWatcher;
import org.opentest4j.TestAbortedException;

/**
 * Her {@code *ApiIT} testini bir {@link ScenarioRun} olarak kaydeder ve sonucu belirler:
 * <ul>
 *   <li>test başarılı → PASS (senaryo gözlem olarak işaretlendiyse GÖZLEM / KARAR BEKLİYOR)</li>
 *   <li>{@link AssertionError} → FAIL (gerçek cevap beklenenden farklı)</li>
 *   <li>test durduruldu (ön koşul, ağ yok, {@code api.run} kapalı) veya {@code @Disabled} → BLOCKED</li>
 *   <li>diğer hatalar → FAIL, "beklenmeyen test hatası" açıklamasıyla</li>
 * </ul>
 * Bütün testler bitince JUnit kök bağlamını kapatırken raporlar bir kez yazılır.
 */
public final class ApiScenarioExtension implements BeforeEachCallback, TestWatcher {

    private static final ExtensionContext.Namespace NAMESPACE = ExtensionContext.Namespace.create(ApiScenarioExtension.class);
    private static final String STARTED = "startedNanos";

    @Override
    public void beforeEach(ExtensionContext context) {
        registerReportHook(context);
        RunRegistry.start(newRun(context));
        context.getStore(NAMESPACE).put(STARTED, System.nanoTime());
        if (!ApiTestSettings.runEnabled()) {
            // Hiçbir hazırlık kodu çalışmadan durur: test verisi oluşturulmaz, ağa çıkılmaz.
            throw new TestAbortedException(ApiRequest.REQUESTS_DISABLED);
        }
    }

    @Override
    public void testSuccessful(ExtensionContext context) {
        finish(context, Outcome.PASS, null);
    }

    @Override
    public void testFailed(ExtensionContext context, Throwable cause) {
        String message = (cause instanceof AssertionError)
                ? cause.getMessage()
                : "Beklenmeyen test hatası: " + cause.getClass().getSimpleName() + ": " + cause.getMessage();
        finish(context, Outcome.FAIL, message);
    }

    @Override
    public void testAborted(ExtensionContext context, Throwable cause) {
        finish(context, Outcome.BLOCKED, cause == null ? "Test durduruldu." : cause.getMessage());
    }

    @Override
    public void testDisabled(ExtensionContext context, Optional<String> reason) {
        registerReportHook(context);
        ScenarioRun run = newRun(context);
        run.finish(Outcome.BLOCKED, reason.orElse("Senaryo devre dışı."), 0);
        RunRegistry.finish(run);
    }

    private void finish(ExtensionContext context, Outcome outcome, String message) {
        ScenarioRun run = RunRegistry.current().orElseGet(() -> newRun(context));
        Long started = context.getStore(NAMESPACE).get(STARTED, Long.class);
        long elapsedMs = started == null ? 0 : (System.nanoTime() - started) / 1_000_000;
        run.finish(outcome, message, elapsedMs);
        RunRegistry.finish(run);
    }

    private static ScenarioRun newRun(ExtensionContext context) {
        Method method = context.getRequiredTestMethod();
        String module = context.getRequiredTestClass().getSimpleName().replace("ApiIT", "");
        Scenario scenario = method.getAnnotation(Scenario.class);
        if (scenario == null) {
            return new ScenarioRun(method.getName(), context.getDisplayName(), "", "", "—", "—", "—",
                    module, method.getName());
        }
        return ScenarioRun.of(scenario, module, method.getName());
    }

    private static void registerReportHook(ExtensionContext context) {
        context.getRoot().getStore(NAMESPACE).computeIfAbsent(ReportHook.class, key -> {
            EnvPreflight.report().forEach(RunRegistry::addRunNote);
            return new ReportHook();
        }, ReportHook.class);
    }

    /** JUnit kök bağlamı kapanırken (bütün testler bittiğinde) raporları yazar. */
    static final class ReportHook implements AutoCloseable {
        @Override
        public void close() {
            ReportWriter.writeAll();
        }
    }
}
