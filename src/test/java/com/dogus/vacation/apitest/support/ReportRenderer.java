package com.dogus.vacation.apitest.support;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

import tools.jackson.databind.json.JsonMapper;

/**
 * Zenginleştirilmiş sonuç modelinden ({@link ReportEnricher}) üç dosya yazar: {@code results.json},
 * {@code API_TEST_REPORT.html} ve {@code API_TEST_REPORT.md}. HTML ve Markdown aynı modelden üretildiği için
 * içerikleri tutarlıdır.
 */
public final class ReportRenderer {

    /** Markdown'da cevap gövdesinin en fazla bu kadar karakteri gösterilir; tamamı HTML raporundadır. */
    static final int MD_BODY_LIMIT = 1500;

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ReportRenderer() {
    }

    public static void render(Map<String, Object> model, Path reportDir) throws IOException {
        Files.createDirectories(reportDir);
        String json = JSON.writerWithDefaultPrettyPrinter().writeValueAsString(model);
        Files.writeString(reportDir.resolve(ReportWriter.JSON_FILE), json, StandardCharsets.UTF_8);
        Files.writeString(reportDir.resolve(ReportWriter.HTML), html(json), StandardCharsets.UTF_8);
        Files.writeString(reportDir.resolve(ReportWriter.MARKDOWN), markdown(model), StandardCharsets.UTF_8);
    }

    // ---------------------------------------------------------------- HTML

    private static String html(String json) throws IOException {
        try (InputStream template = ReportRenderer.class.getResourceAsStream("api-test-report-template.html")) {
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
    static String markdown(Map<String, Object> model) {
        Map<String, Object> s = (Map<String, Object>) model.get("summary");
        List<Map<String, Object>> scenarios = (List<Map<String, Object>>) model.get("scenarios");
        List<Map<String, Object>> categories = (List<Map<String, Object>>) model.get("categories");
        StringBuilder md = new StringBuilder();

        md.append("# API Test Raporu — Çalışan İzin Yönetim Sistemi\n\n");
        md.append("Bu rapor, uygulamanın REST API'sinin **gerçek HTTP istekleriyle** test edilmesinin sonuçlarını içerir. ")
                .append("Testler çalışan uygulamaya (yerel sunucu, geliştirme veritabanına bağlı) istek gönderir; her senaryo için ")
                .append("gönderilen istek, beklenen sonuç ve API'nin gerçek cevabı karşılaştırılır. Senaryo açıklamaları doğrudan ")
                .append("test kodundaki tanımlardan (`@Scenario`) alınmıştır. Hassas değerler (şifre, erişim anahtarı/JWT, ")
                .append("`Authorization` başlığı, veritabanı bağlantı bilgisi) `***` ile gizlenmiştir.\n\n");
        md.append("| Bilgi | Değer |\n|---|---|\n");
        md.append("| Koşu no | `").append(model.get("runId")).append("` |\n");
        if (model.get("regeneratedAt") != null) {
            md.append("| Testlerin çalıştığı zaman | ").append(model.get("generatedAt")).append(" (Europe/Istanbul) |\n");
            md.append("| Raporun yeniden üretildiği zaman | ").append(model.get("regeneratedAt"))
                    .append(" (kaydedilmiş sonuçlardan; yeni istek gönderilmedi) |\n");
        } else {
            md.append("| Rapor zamanı | ").append(model.get("generatedAt")).append(" (Europe/Istanbul) |\n");
        }
        md.append("| Test kayıt öneki | `").append(model.get("prefix")).append("` |\n");
        md.append("| Hedef API | ").append(model.get("baseUrl")).append(" |\n");
        md.append("| Gerçek HTTP istekleri | ").append(Boolean.TRUE.equals(model.get("requestsEnabled"))
                ? "Açık" : "**Kapalı** — hiçbir istek gönderilmedi").append(" |\n");
        md.append("| Gönderilen HTTP isteği | ").append(s.get("httpRequests")).append(" |\n\n");

        md.append("## 1. Genel sonuçlar\n\n");
        md.append("| Toplam senaryo | Çalıştırılan | PASS | FAIL | BLOCKED | GÖZLEM | Başarı oranı¹ | Toplama göre PASS² | Süre |\n");
        md.append("|---|---|---|---|---|---|---|---|---|\n");
        md.append("| ").append(s.get("total")).append(" | ").append(s.get("executed")).append(" | ").append(s.get("pass"))
                .append(" | ").append(s.get("fail")).append(" | ").append(s.get("blocked")).append(" | ")
                .append(s.get("observation")).append(" | ").append(s.get("successRate")).append(" | ")
                .append(s.get("passOfTotal")).append(" | ").append(seconds(((Number) s.get("durationMs")).longValue()))
                .append(" |\n\n");
        md.append("¹ PASS / (PASS + FAIL): sonucu kesin değerlendirilen (çalıştırılan) senaryolar içinde. ")
                .append("² PASS / toplam senaryo. BLOCKED senaryolar çalıştırılmamıştır; başarılı veya başarısız sayılmaz ")
                .append("ve başarı oranına girmez.\n\n");

        md.append("## 2. Kategorilere göre sonuçlar\n\n");
        md.append("| Kategori | Kapsam | Senaryo | PASS | FAIL | BLOCKED | GÖZLEM | Senaryo kimlikleri |\n");
        md.append("|---|---|---|---|---|---|---|---|\n");
        categories.forEach(c -> md.append("| ").append(c.get("label")).append(" | ").append(cell(c.get("description")))
                .append(" | ").append(c.get("total")).append(" | ").append(c.get("pass")).append(" | ")
                .append(c.get("fail")).append(" | ").append(c.get("blocked")).append(" | ").append(c.get("observation"))
                .append(" | ").append(String.join(", ", (List<String>) c.get("ids"))).append(" |\n"));
        md.append('\n');

        md.append("## 3. Endpoint bazında sonuçlar\n\n| Endpoint | Toplam | PASS | FAIL | BLOCKED | GÖZLEM |\n|---|---|---|---|---|---|\n");
        ((List<Map<String, Object>>) model.get("endpoints")).forEach(e -> md.append("| `").append(e.get("endpoint"))
                .append("` | ").append(e.get("total")).append(" | ").append(e.get("pass")).append(" | ")
                .append(e.get("fail")).append(" | ").append(e.get("blocked")).append(" | ")
                .append(e.get("observation")).append(" |\n"));
        md.append('\n');

        md.append("## 4. Başarısız senaryolar (FAIL)\n\n");
        list(md, scenarios, "FAIL", "Başarısız senaryo yok.");
        md.append("## 5. Çalıştırılmayan senaryolar (BLOCKED) ve nedenleri\n\n");
        list(md, scenarios, "BLOCKED", "Çalıştırılmayan senaryo yok.");
        md.append("## 6. GÖZLEM / KARAR BEKLİYOR\n\n");
        list(md, scenarios, "OBSERVATION", "Gözlem kaydı yok.");

        md.append("## 7. Senaryo ayrıntıları\n\n");
        md.append("Her senaryo için: test sınıfı ve metodu, doğrulanan iş kuralı, amaç, ön koşullar, gönderilen istek, ")
                .append("beklenen ve gerçekleşen sonuç, HTTP durum kodları, test adımları ve sonuç açıklaması. ")
                .append("\"Hazırlık\" adımları senaryonun ön koşulunu kuran gerçek isteklerdir; \"Test\" adımları senaryonun ")
                .append("asıl doğruladığı isteklerdir.\n\n");
        int categoryNo = 0;
        for (Map<String, Object> c : categories) {
            categoryNo++;
            md.append("### 7.").append(categoryNo).append(". ").append(c.get("label")).append("\n\n")
                    .append(c.get("description")).append(" (").append(c.get("total")).append(" senaryo: ")
                    .append(c.get("pass")).append(" PASS, ").append(c.get("fail")).append(" FAIL, ")
                    .append(c.get("blocked")).append(" BLOCKED)\n\n");
            scenarios.stream().filter(x -> c.get("key").equals(x.get("category")))
                    .forEach(x -> scenarioBlock(md, x));
        }

        md.append("## 8. Koşu notları\n\n");
        List<String> notes = (List<String>) model.get("runNotes");
        if (notes.isEmpty()) {
            md.append("Not yok.\n\n");
        } else {
            notes.forEach(n -> md.append("- ").append(oneLine(n)).append('\n'));
            md.append('\n');
        }

        accounts(md, (List<Map<String, Object>>) model.getOrDefault("accounts", List.of()));
        records(md, (List<Map<String, Object>>) model.get("records"));

        md.append("## 11. Terimler sözlüğü\n\n| Terim | Anlamı |\n|---|---|\n");
        ((List<Map<String, Object>>) model.get("glossary")).forEach(g -> md.append("| ").append(g.get("term"))
                .append(" | ").append(cell(g.get("meaning"))).append(" |\n"));
        md.append("\nİstek/cevap gövdelerinin tamamı ve filtreleme için `").append(ReportWriter.HTML)
                .append("` dosyasına bakın.\n");
        return md.toString();
    }

    @SuppressWarnings("unchecked")
    private static void scenarioBlock(StringBuilder md, Map<String, Object> x) {
        md.append("#### ").append(x.get("id")).append(" — ").append(x.get("name")).append("\n\n");
        md.append("| Alan | Değer |\n|---|---|\n");
        row(md, "Test sonucu", "**" + x.get("outcomeLabel") + "**");
        row(md, "Test sınıfı / metodu", "`" + x.get("testClass") + "." + x.get("testMethod") + "`");
        row(md, "Doğrulanan iş kuralı", x.get("rule"));
        row(md, "Öncelik", x.get("priority"));
        row(md, "Test amacı", x.get("purpose"));
        row(md, "Ön koşullar", x.get("preconditions"));
        row(md, "HTTP metodu", x.get("httpMethod"));
        row(md, "Endpoint", "`" + x.get("endpoint") + "`");
        row(md, "Beklenen sonuç", x.get("expected"));
        row(md, "Gerçekleşen sonuç", x.get("actualDetail"));
        row(md, "HTTP durum (beklenen → gerçek)", x.get("httpExpected") + " → " + x.get("httpActual"));
        if (!((List<?>) x.get("errorCodes")).isEmpty()) {
            row(md, "Cevaptaki hata kodu", String.join(", ", (List<String>) x.get("errorCodes")));
        }
        row(md, "Süre", x.get("durationMs") + " ms");
        md.append('\n');
        md.append("**Sonuç açıklaması:** ").append(oneLine(x.get("explanation"))).append("\n\n");
        ((List<String>) x.get("catalogWarnings")).forEach(w -> md.append("> Not: ").append(w).append("\n\n"));
        ((List<String>) x.get("notes")).forEach(n -> md.append("> Dokümantasyon notu: ").append(oneLine(n)).append("\n\n"));

        md.append("**Test adımları**\n\n");
        List<Map<String, Object>> steps = (List<Map<String, Object>>) x.get("steps");
        if (steps.isEmpty()) {
            List<String> planned = (List<String>) x.get("plannedSteps");
            if (planned.isEmpty()) {
                md.append("Senaryo çalıştırılmadı; istek gönderilmedi.\n\n");
            } else {
                md.append("Senaryo çalıştırılmadı. Test metodundaki planlanan adımlar (gerçekleşmedi):\n\n");
                for (int i = 0; i < planned.size(); i++) {
                    md.append(i + 1).append(". ").append(planned.get(i)).append('\n');
                }
                md.append('\n');
            }
        } else {
            for (int i = 0; i < steps.size(); i++) {
                Map<String, Object> st = steps.get(i);
                md.append(i + 1).append(". [").append(st.get("kind")).append("] ").append(oneLine(st.get("text")))
                        .append(" — `").append(st.get("request")).append("` → beklenen ")
                        .append(st.get("expectedStatus") == null ? "—" : st.get("expectedStatus"))
                        .append(", gerçek ").append(st.get("actualStatus")).append('\n');
            }
            md.append('\n');
        }

        List<Map<String, Object>> main = ((List<Map<String, Object>>) x.get("exchanges")).stream()
                .filter(e -> !Boolean.TRUE.equals(e.get("setup"))).toList();
        List<Map<String, Object>> checks = main.stream()
                .flatMap(e -> ((List<Map<String, Object>>) e.get("checks")).stream()).toList();
        if (!checks.isEmpty()) {
            md.append("**Cevap kontrolleri (Expected / Actual)**\n\n| Kontrol | Beklenen | Gerçek | Sonuç |\n|---|---|---|---|\n");
            checks.forEach(c -> md.append("| ").append(cell(c.get("description"))).append(" | ").append(cell(c.get("expected")))
                    .append(" | ").append(cell(c.get("actual"))).append(" | ")
                    .append(Boolean.TRUE.equals(c.get("passed")) ? "tuttu" : "**tutmadı**").append(" |\n"));
            md.append('\n');
        }

        int no = 0;
        for (Map<String, Object> e : main) {
            no++;
            md.append("**İstek ").append(no).append(":** `").append(e.get("method")).append(' ').append(e.get("path"))
                    .append("` — ").append(oneLine(e.get("step"))).append("\n\n");
            md.append("- Başlıklar: ").append(headers((Map<String, Object>) e.get("requestHeaders"))).append('\n');
            md.append("- Beklenen HTTP: ").append(e.get("expectedStatus") == null ? "—" : e.get("expectedStatus"))
                    .append(", gerçek HTTP: ").append(e.get("actualStatus")).append("\n\n");
            if (e.get("requestBody") != null) {
                md.append("İstek gövdesi:\n\n```json\n").append(e.get("requestBody")).append("\n```\n\n");
            } else {
                md.append("İstek gövdesi: yok.\n\n");
            }
            md.append("Gerçek cevap:\n\n```json\n").append(truncate(e.get("responseBody"))).append("\n```\n\n");
        }
        md.append("---\n\n");
    }

    @SuppressWarnings("unchecked")
    private static void list(StringBuilder md, List<Map<String, Object>> scenarios, String outcome, String empty) {
        List<Map<String, Object>> rows = scenarios.stream().filter(x -> outcome.equals(x.get("outcome"))).toList();
        if (rows.isEmpty()) {
            md.append(empty).append("\n\n");
            return;
        }
        md.append("| ID | Senaryo | Kategori | Endpoint | Açıklama |\n|---|---|---|---|---|\n");
        rows.forEach(x -> md.append("| ").append(x.get("id")).append(" | ").append(cell(x.get("name"))).append(" | ")
                .append(x.get("categoryLabel")).append(" | `").append(x.get("endpoint")).append("` | ")
                .append(cell(x.get("explanation"))).append(" |\n"));
        md.append('\n');
    }

    private static void accounts(StringBuilder md, List<Map<String, Object>> accounts) {
        md.append("## 9. Kullanılan QA hesapları (").append(accounts.size()).append(")\n\n");
        if (accounts.isEmpty()) {
            md.append("Bu koşuda QA hesabı kullanılmadı.\n\n");
            return;
        }
        Map<String, long[]> byRole = new TreeMap<>();
        accounts.forEach(a -> byRole.computeIfAbsent(String.valueOf(a.get("role")), k -> new long[2])
                ["oluşturuldu".equals(a.get("state")) ? 0 : 1]++);
        md.append("| Rol | Bu koşuda oluşturulan | Yeniden kullanılan |\n|---|---|---|\n");
        byRole.forEach((role, c) -> md.append("| ").append(role).append(" | ").append(c[0]).append(" | ").append(c[1]).append(" |\n"));
        md.append("\n| Rol | Id | Hesap | Durum |\n|---|---|---|---|\n");
        accounts.forEach(a -> md.append("| ").append(a.get("role")).append(" | ").append(a.get("id")).append(" | ")
                .append(cell(a.get("label"))).append(" | ").append(a.get("state")).append(" |\n"));
        md.append('\n');
    }

    private static void records(StringBuilder md, List<Map<String, Object>> records) {
        md.append("## 10. Bu koşuda oluşturulan test verileri (").append(records.size()).append(")\n\n");
        if (records.isEmpty()) {
            md.append("Bu koşuda veritabanında kayıt oluşturulmadı.\n\n");
            return;
        }
        md.append("| Tür | Id | Ad / e-posta | Senaryo | Zaman |\n|---|---|---|---|---|\n");
        records.forEach(r -> md.append("| ").append(r.get("type")).append(" | ").append(r.get("id")).append(" | ")
                .append(cell(r.get("label"))).append(" | ").append(r.get("scenarioId")).append(" | ")
                .append(r.get("createdAt")).append(" |\n"));
        md.append('\n');
    }

    private static void row(StringBuilder md, String key, Object value) {
        md.append("| ").append(key).append(" | ").append(cell(value)).append(" |\n");
    }

    private static String headers(Map<String, Object> headers) {
        if (headers == null || headers.isEmpty()) {
            return "—";
        }
        StringBuilder text = new StringBuilder();
        headers.forEach((k, v) -> text.append(text.isEmpty() ? "" : ", ").append('`').append(k).append(": ").append(v).append('`'));
        return text.toString();
    }

    private static String truncate(Object body) {
        if (body == null || String.valueOf(body).isBlank()) {
            return "(gövde yok)";
        }
        String text = String.valueOf(body);
        return text.length() <= MD_BODY_LIMIT ? text
                : text.substring(0, MD_BODY_LIMIT) + "\n… (kısaltıldı; tamamı HTML raporunda)";
    }

    private static String seconds(long ms) {
        return String.format(Locale.ROOT, "%.1f sn", ms / 1000.0);
    }

    static String oneLine(Object text) {
        return text == null ? "—" : String.valueOf(text).replace("\r", " ").replace("\n", " ");
    }

    static String cell(Object text) {
        return oneLine(text).replace("|", "\\|");
    }
}
