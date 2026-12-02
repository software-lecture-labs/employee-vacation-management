package com.dogus.vacation.apitest.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Koşunun sonunda sonuç modelini kurar ve raporları yazar:
 * <ul>
 *   <li>{@code target/api-test-report/API_TEST_REPORT.html} — kategorili, filtrelenebilir, ayrıntıları açılır rapor</li>
 *   <li>{@code target/api-test-report/API_TEST_REPORT.md} — aynı içerik, proje raporuna aktarılabilir biçimde</li>
 *   <li>{@code target/api-test-report/results.json} — ham ve zenginleştirilmiş sonuçlar (maskelenmiş)</li>
 *   <li>{@code api-test-history/<koşuNo>/} — aynı dosyalar; {@code mvn clean} silmez</li>
 * </ul>
 * Senaryo açıklamaları {@link ReportEnricher} ile test kodundan, çıktılar {@link ReportRenderer} ile üretilir.
 * Bütün metinler {@link Masking}'den geçmiş olarak yazılır.
 */
public final class ReportWriter {

    public static final String HTML = "API_TEST_REPORT.html";
    public static final String MARKDOWN = "API_TEST_REPORT.md";
    public static final String JSON_FILE = "results.json";

    static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");

    private ReportWriter() {
    }

    /** Koşudaki bütün senaryoları raporlar (JUnit kapanışında çağrılır). */
    static void writeAll() {
        write(ApiTestSettings.reportDir(), ApiTestSettings.historyDir(), ApiTestSettings.runId(),
                RunRegistry.runs(), RunRegistry.records(), RunRegistry.runNotes(), RunRegistry.accounts());
    }

    /** Hesap özeti olmadan (birim testleri için). */
    public static void write(Path reportDir, Path historyDir, String runId, List<ScenarioRun> runs,
                             List<RunRegistry.CreatedRecord> records, List<String> runNotes) {
        write(reportDir, historyDir, runId, runs, records, runNotes, List.of());
    }

    /** Verilen sonuçları raporlar; birim testlerinde geçici klasörle çağrılır. */
    public static void write(Path reportDir, Path historyDir, String runId, List<ScenarioRun> runs,
                             List<RunRegistry.CreatedRecord> records, List<String> runNotes,
                             List<RunRegistry.QaAccount> accounts) {
        Map<String, Object> model = model(runId, runs, records, runNotes, accounts);
        ReportEnricher.enrich(model);
        try {
            ReportRenderer.render(model, reportDir);
            copyToHistory(reportDir, historyDir, runId, model);
        } catch (IOException e) {
            throw new UncheckedIOException("API test raporu yazılamadı: " + reportDir, e);
        }
    }

    // ---------------------------------------------------------------- model

    private static Map<String, Object> model(String runId, List<ScenarioRun> runs, List<RunRegistry.CreatedRecord> records,
                                             List<String> runNotes, List<RunRegistry.QaAccount> accounts) {
        Map<String, Object> model = new LinkedHashMap<>();
        model.put("runId", runId);
        model.put("prefix", "QA-" + runId);
        model.put("generatedAt", OffsetDateTime.now(ApiTestSettings.ZONE).format(TIME));
        model.put("baseUrl", Masking.text(ApiTestSettings.baseUrl()));
        model.put("requestsEnabled", ApiTestSettings.runEnabled());
        model.put("summary", summary(runs));
        model.put("endpoints", endpointSummary(runs));
        model.put("runNotes", runNotes);
        model.put("scenarios", runs.stream().map(ReportWriter::scenario).toList());
        model.put("records", records.stream().map(r -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", r.type());
            m.put("id", r.id());
            m.put("label", r.label());
            m.put("scenarioId", r.scenarioId());
            m.put("createdAt", r.createdAt().format(TIME));
            return m;
        }).toList());
        model.put("accounts", accounts.stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("role", a.role());
            m.put("id", a.id());
            m.put("label", a.label());
            m.put("state", a.state());
            return m;
        }).toList());
        return model;
    }

    private static Map<String, Object> summary(List<ScenarioRun> runs) {
        Map<Outcome, Integer> counts = counts(runs);
        int pass = counts.get(Outcome.PASS);
        int fail = counts.get(Outcome.FAIL);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("total", runs.size());
        summary.put("executed", runs.size() - counts.get(Outcome.BLOCKED));
        summary.put("pass", pass);
        summary.put("fail", fail);
        summary.put("blocked", counts.get(Outcome.BLOCKED));
        summary.put("observation", counts.get(Outcome.OBSERVATION));
        summary.put("successRate", percent(pass, pass + fail));
        summary.put("passOfTotal", percent(pass, runs.size()));
        summary.put("durationMs", runs.stream().mapToLong(ScenarioRun::durationMs).sum());
        summary.put("httpRequests", runs.stream().mapToInt(r -> r.exchanges().size()).sum());
        return summary;
    }

    private static List<Map<String, Object>> endpointSummary(List<ScenarioRun> runs) {
        Map<String, List<ScenarioRun>> byEndpoint = new TreeMap<>();
        runs.forEach(r -> byEndpoint.computeIfAbsent(r.endpoint(), k -> new ArrayList<>()).add(r));
        List<Map<String, Object>> rows = new ArrayList<>();
        byEndpoint.forEach((endpoint, list) -> {
            Map<Outcome, Integer> counts = counts(list);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("endpoint", endpoint);
            row.put("total", list.size());
            row.put("pass", counts.get(Outcome.PASS));
            row.put("fail", counts.get(Outcome.FAIL));
            row.put("blocked", counts.get(Outcome.BLOCKED));
            row.put("observation", counts.get(Outcome.OBSERVATION));
            rows.add(row);
        });
        return rows;
    }

    private static Map<String, Object> scenario(ScenarioRun r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.id());
        m.put("name", r.name());
        m.put("module", r.module());
        m.put("priority", r.priority());
        m.put("purpose", r.purpose());
        m.put("preconditions", r.preconditions());
        m.put("endpoint", r.endpoint());
        m.put("expected", r.expected());
        m.put("actual", r.actualSummary());
        m.put("outcome", r.outcome().name());
        m.put("outcomeLabel", r.outcome().label());
        m.put("failure", r.failure());
        m.put("observation", r.observation());
        m.put("notes", r.notes());
        m.put("durationMs", r.durationMs());
        m.put("startedAt", r.startedAt().format(TIME));
        m.put("testMethod", r.testMethod());
        m.put("exchanges", r.exchanges().stream().map(e -> {
            Map<String, Object> x = new LinkedHashMap<>();
            x.put("step", e.step());
            x.put("setup", e.setup());
            x.put("method", e.method());
            x.put("path", e.path());
            x.put("requestHeaders", e.requestHeaders());
            x.put("requestBody", e.requestBody());
            x.put("expectedStatus", e.expectedStatus());
            x.put("actualStatus", e.actualStatus());
            x.put("responseHeaders", e.responseHeaders());
            x.put("responseBody", e.responseBody());
            x.put("durationMs", e.durationMs());
            x.put("checks", e.checks().stream().map(c -> {
                Map<String, Object> cm = new LinkedHashMap<>();
                cm.put("description", c.description());
                cm.put("expected", c.expected());
                cm.put("actual", c.actual());
                cm.put("passed", c.passed());
                return cm;
            }).toList());
            return x;
        }).toList());
        return m;
    }

    private static Map<Outcome, Integer> counts(List<ScenarioRun> runs) {
        Map<Outcome, Integer> counts = new EnumMap<>(Outcome.class);
        for (Outcome o : Outcome.values()) {
            counts.put(o, 0);
        }
        runs.forEach(r -> counts.merge(r.outcome(), 1, Integer::sum));
        return counts;
    }

    private static String percent(int part, int whole) {
        return whole == 0 ? "—" : String.format(Locale.ROOT, "%.1f%%", 100.0 * part / whole);
    }

    // ---------------------------------------------------------------- geçmiş

    @SuppressWarnings("unchecked")
    private static void copyToHistory(Path reportDir, Path historyDir, String runId, Map<String, Object> model)
            throws IOException {
        Path target = historyDir.resolve(runId);
        Files.createDirectories(target);
        for (String file : List.of(HTML, MARKDOWN, JSON_FILE)) {
            Files.copy(reportDir.resolve(file), target.resolve(file), StandardCopyOption.REPLACE_EXISTING);
        }
        Path index = historyDir.resolve("INDEX.md");
        if (!Files.exists(index)) {
            Files.writeString(index, "# API test koşuları\n\n| Koşu no | Rapor zamanı | Toplam | PASS | FAIL | BLOCKED | GÖZLEM | Rapor |\n"
                    + "|---|---|---|---|---|---|---|---|\n", StandardCharsets.UTF_8);
        }
        Map<String, Object> s = (Map<String, Object>) model.get("summary");
        String line = "| " + runId + " | " + model.get("generatedAt") + " | " + s.get("total") + " | " + s.get("pass")
                + " | " + s.get("fail") + " | " + s.get("blocked") + " | " + s.get("observation") + " | ["
                + HTML + "](" + runId + "/" + HTML + ") |\n";
        Files.writeString(index, line, StandardCharsets.UTF_8, StandardOpenOption.APPEND);
    }
}
