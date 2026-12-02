package com.dogus.vacation.apitest.support;

import java.io.IOException;
import java.io.InputStream;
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

import tools.jackson.databind.json.JsonMapper;

/**
 * Koşunun sonunda üç dosya yazar ve aynısını geçmiş klasörüne kopyalar:
 * <ul>
 *   <li>{@code target/api-test-report/API_TEST_REPORT.html} — filtrelenebilir, ayrıntıları açılır rapor</li>
 *   <li>{@code target/api-test-report/API_TEST_REPORT.md} — özet ve önemli bulgular</li>
 *   <li>{@code target/api-test-report/results.json} — ham sonuçlar (maskelenmiş)</li>
 *   <li>{@code api-test-history/<koşuNo>/} — aynı dosyalar; {@code mvn clean} silmez</li>
 * </ul>
 * Bütün metinler {@link Masking}'den geçmiş olarak yazılır.
 */
public final class ReportWriter {

    public static final String HTML = "API_TEST_REPORT.html";
    public static final String MARKDOWN = "API_TEST_REPORT.md";
    public static final String JSON_FILE = "results.json";

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss");
    private static final JsonMapper JSON = JsonMapper.builder().build();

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
        Map<String, Object> model = model(runId, runs, records, runNotes);
        model.put("accounts", accounts.stream().map(a -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("role", a.role());
            m.put("id", a.id());
            m.put("label", a.label());
            m.put("state", a.state());
            return m;
        }).toList());
        try {
            Files.createDirectories(reportDir);
            String json = JSON.writerWithDefaultPrettyPrinter().writeValueAsString(model);
            Files.writeString(reportDir.resolve(JSON_FILE), json, StandardCharsets.UTF_8);
            Files.writeString(reportDir.resolve(HTML), html(json), StandardCharsets.UTF_8);
            Files.writeString(reportDir.resolve(MARKDOWN), markdown(model, runs, records, runNotes, accounts),
                    StandardCharsets.UTF_8);
            copyToHistory(reportDir, historyDir, runId, model);
        } catch (IOException e) {
            throw new UncheckedIOException("API test raporu yazılamadı: " + reportDir, e);
        }
    }

    // ---------------------------------------------------------------- model

    private static Map<String, Object> model(String runId, List<ScenarioRun> runs,
                                             List<RunRegistry.CreatedRecord> records, List<String> runNotes) {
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

    // ---------------------------------------------------------------- HTML

    private static String html(String json) throws IOException {
        try (InputStream template = ReportWriter.class.getResourceAsStream("api-test-report-template.html")) {
            if (template == null) {
                throw new IOException("Rapor şablonu bulunamadı: api-test-report-template.html");
            }
            String page = new String(template.readAllBytes(), StandardCharsets.UTF_8);
            // </script> kapanışı JSON içinde sayfayı bozmasın
            return page.replace("/*__REPORT_DATA__*/null", json.replace("</", "<\\/"));
        }
    }

    // ---------------------------------------------------------------- Markdown

    @SuppressWarnings("unchecked")
    private static String markdown(Map<String, Object> model, List<ScenarioRun> runs,
                                   List<RunRegistry.CreatedRecord> records, List<String> runNotes,
                                   List<RunRegistry.QaAccount> accounts) {
        Map<String, Object> s = (Map<String, Object>) model.get("summary");
        StringBuilder md = new StringBuilder();
        md.append("# API Test Raporu\n\n");
        md.append("| | |\n|---|---|\n");
        md.append("| Koşu no | `").append(model.get("runId")).append("` |\n");
        md.append("| Test kayıt öneki | `").append(model.get("prefix")).append("` |\n");
        md.append("| Rapor zamanı | ").append(model.get("generatedAt")).append(" (Europe/Istanbul) |\n");
        md.append("| Hedef API | ").append(model.get("baseUrl")).append(" |\n");
        md.append("| Gerçek HTTP istekleri | ").append(Boolean.TRUE.equals(model.get("requestsEnabled"))
                ? "Açık (`-Dapi.run=true`)" : "**Kapalı** — hiçbir istek gönderilmedi").append(" |\n");
        md.append("| Gönderilen HTTP isteği | ").append(s.get("httpRequests")).append(" |\n\n");
        md.append("> Hassas değerler (JWT, şifre, `Authorization`, bağlantı bilgileri) maskelenmiştir (`***`).\n\n");

        md.append("## 1. Genel özet\n\n");
        md.append("| Toplam | PASS | FAIL | BLOCKED | GÖZLEM / KARAR BEKLİYOR | Başarı oranı¹ | Toplama göre PASS² | Süre |\n");
        md.append("|---|---|---|---|---|---|---|---|\n");
        md.append("| ").append(s.get("total")).append(" | ").append(s.get("pass")).append(" | ").append(s.get("fail"))
                .append(" | ").append(s.get("blocked")).append(" | ").append(s.get("observation")).append(" | ")
                .append(s.get("successRate")).append(" | ").append(s.get("passOfTotal")).append(" | ")
                .append(seconds((Long) s.get("durationMs"))).append(" |\n\n");
        md.append("¹ PASS / (PASS + FAIL): sonucu kesin değerlendirilen testler içinde. ")
                .append("² PASS / toplam senaryo.\n\n");
        md.append("Gerçekten çalıştırılan senaryo: **").append(s.get("executed")).append("** / ").append(s.get("total"))
                .append(". BLOCKED senaryolar çalıştırılmamıştır; başarılı veya başarısız sayılmaz ve başarı ")
                .append("oranına girmez. GÖZLEM senaryoları çalıştırılmış ama PASS/FAIL verilmemiştir.\n\n");

        md.append("## 2. Koşu notları\n\n");
        if (runNotes.isEmpty()) {
            md.append("Not yok.\n\n");
        } else {
            runNotes.forEach(n -> md.append("- ").append(n).append('\n'));
            md.append('\n');
        }

        md.append("## 3. Endpoint bazında sonuçlar\n\n| Endpoint | Toplam | PASS | FAIL | BLOCKED | GÖZLEM |\n|---|---|---|---|---|---|\n");
        ((List<Map<String, Object>>) model.get("endpoints")).forEach(e -> md.append("| `").append(e.get("endpoint"))
                .append("` | ").append(e.get("total")).append(" | ").append(e.get("pass")).append(" | ")
                .append(e.get("fail")).append(" | ").append(e.get("blocked")).append(" | ")
                .append(e.get("observation")).append(" |\n"));
        md.append('\n');

        md.append("## 4. Başarısız testler ve açıklamaları\n\n");
        appendList(md, runs, Outcome.FAIL, ScenarioRun::failure, "Başarısız test yok.");

        md.append("## 5. GÖZLEM / KARAR BEKLİYOR\n\n");
        appendList(md, runs, Outcome.OBSERVATION, ScenarioRun::observation, "Gözlem kaydı yok.");

        md.append("## 6. Çalıştırılmayan senaryolar (BLOCKED) ve nedenleri\n\n");
        appendList(md, runs, Outcome.BLOCKED, ScenarioRun::failure, "Engellenen senaryo yok.");

        md.append("## 7. Dokümantasyondan sapmalar ve notlar\n\n");
        List<ScenarioRun> withNotes = runs.stream().filter(r -> !r.notes().isEmpty()).toList();
        if (withNotes.isEmpty()) {
            md.append("Not yok.\n\n");
        } else {
            withNotes.forEach(r -> r.notes().forEach(n -> md.append("- **").append(r.id()).append("** — ")
                    .append(oneLine(n)).append('\n')));
            md.append('\n');
        }

        md.append("## 8. Kullanılan QA hesapları (").append(accounts.size()).append(")\n\n");
        if (accounts.isEmpty()) {
            md.append("Bu koşuda QA hesabı kullanılmadı.\n\n");
        } else {
            Map<String, long[]> byRole = new TreeMap<>();
            accounts.forEach(a -> {
                long[] c = byRole.computeIfAbsent(a.role(), k -> new long[2]);
                c["oluşturuldu".equals(a.state()) ? 0 : 1]++;
            });
            md.append("| Rol | Bu koşuda oluşturulan | Yeniden kullanılan |\n|---|---|---|\n");
            byRole.forEach((role, c) -> md.append("| ").append(role).append(" | ").append(c[0]).append(" | ")
                    .append(c[1]).append(" |\n"));
            md.append("\n| Rol | Id | Hesap | Durum |\n|---|---|---|---|\n");
            accounts.forEach(a -> md.append("| ").append(a.role()).append(" | ").append(a.id()).append(" | ")
                    .append(cell(a.label())).append(" | ").append(a.state()).append(" |\n"));
            md.append('\n');
        }

        md.append("## 9. Oluşturulan test verileri (").append(records.size()).append(")\n\n");
        if (records.isEmpty()) {
            md.append("Bu koşuda veritabanında kayıt oluşturulmadı.\n\n");
        } else {
            md.append("| Tür | Id | Ad / e-posta | Senaryo | Zaman |\n|---|---|---|---|---|\n");
            records.forEach(r -> md.append("| ").append(r.type()).append(" | ").append(r.id()).append(" | ")
                    .append(cell(r.label())).append(" | ").append(r.scenarioId()).append(" | ")
                    .append(r.createdAt().format(TIME)).append(" |\n"));
            md.append('\n');
        }

        md.append("## 10. Bütün senaryolar\n\n| ID | Senaryo | Öncelik | Endpoint | Beklenen | Gerçek | Sonuç | Süre |\n")
                .append("|---|---|---|---|---|---|---|---|\n");
        runs.forEach(r -> md.append("| ").append(r.id()).append(" | ").append(cell(r.name())).append(" | ")
                .append(r.priority()).append(" | `").append(r.endpoint()).append("` | ").append(cell(r.expected()))
                .append(" | ").append(cell(r.actualSummary())).append(" | **").append(r.outcome().label())
                .append("** | ").append(r.durationMs()).append(" ms |\n"));
        md.append("\nİstek/cevap ayrıntıları için `").append(HTML).append("` dosyasına bakın.\n");
        return md.toString();
    }

    private static void appendList(StringBuilder md, List<ScenarioRun> runs, Outcome outcome,
                                   java.util.function.Function<ScenarioRun, String> text, String empty) {
        List<ScenarioRun> list = runs.stream().filter(r -> r.outcome() == outcome).toList();
        if (list.isEmpty()) {
            md.append(empty).append("\n\n");
            return;
        }
        list.forEach(r -> md.append("- **").append(r.id()).append(" — ").append(r.name()).append("** (`")
                .append(r.endpoint()).append("`): ").append(oneLine(text.apply(r))).append('\n'));
        md.append('\n');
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

    private static String seconds(long ms) {
        return String.format(Locale.ROOT, "%.1f sn", ms / 1000.0);
    }

    private static String oneLine(String text) {
        return text == null ? "—" : text.replace("\r", " ").replace("\n", " ");
    }

    private static String cell(String text) {
        return oneLine(text).replace("|", "\\|");
    }
}
