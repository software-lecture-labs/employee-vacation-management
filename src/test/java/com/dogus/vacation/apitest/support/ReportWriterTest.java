package com.dogus.vacation.apitest.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Rapor altyapısını örnek (sahte) sonuçlarla dener: dört sonuç türünün sayılması, maskeleme ve
 * geçmiş klasörü. Ağa çıkmaz; dosyalar geçici klasöre yazılır.
 */
class ReportWriterTest {

    @TempDir
    Path tmp;

    @Test
    void writesHtmlMarkdownJsonAndHistoryWithCountsAndMasking() throws IOException {
        ScenarioRun pass = run("AUTH-01", "POST /api/auth/login");
        pass.addExchange(new Exchange("Giriş", false, "POST", "/api/auth/login",
                Masking.headers(Map.of("Content-Type", "application/json")),
                Masking.body("{\"email\":\"a@qa-test.local\",\"password\":\"Ornek-Sifre-9\"}"), 200, 200,
                Map.of(), Masking.body("{\"accessToken\":\"eyJa.eyJb.cc\",\"tokenType\":\"Bearer\"}"), 12));
        pass.finish(Outcome.PASS, null, 15);
        ScenarioRun fail = run("LR-06", "POST /api/leave-requests");
        fail.finish(Outcome.FAIL, "beklenen HTTP 409, gelen HTTP 201", 20);
        ScenarioRun blocked = run("ACC-01", "POST /api/leave-balances/accruals");
        blocked.finish(Outcome.BLOCKED, "Onay bekliyor", 0);
        ScenarioRun observation = run("R-5", "POST /api/leave-types");
        observation.markObservation("Beklenen davranış belirsiz");
        observation.finish(Outcome.PASS, null, 5);
        List<RunRegistry.CreatedRecord> records = List.of(new RunRegistry.CreatedRecord(
                "Çalışan (EMPLOYEE)", 42L, "QA-1 Çalışan 001 <qa.1.001@qa-test.local>", "AUTH-01",
                java.time.OffsetDateTime.now(ApiTestSettings.ZONE)));

        Path reports = tmp.resolve("target/api-test-report");
        Path history = tmp.resolve("api-test-history");
        ReportWriter.write(reports, history, "20990101-000000", List.of(pass, fail, blocked, observation), records,
                List.of("Aktif İK sayısı 1 arttı."));

        String md = Files.readString(reports.resolve(ReportWriter.MARKDOWN));
        String html = Files.readString(reports.resolve(ReportWriter.HTML));
        assertThat(md).contains("| 4 | 3 | 1 | 1 | 1 | 1 | 50.0% | 25.0% |")
                .contains("#### AUTH-01", "Kimlik doğrulama ve profil", "AuthApiIT.metot")
                .contains("koddakinden (validCredentialsReturnAToken) farklı")
                .contains("GÖZLEM / KARAR BEKLİYOR", "Onay bekliyor", "qa.1.001@qa-test.local", "Aktif İK sayısı 1 arttı.");
        assertThat(html).contains("\"runId\" : \"20990101-000000\"").doesNotContain("/*__REPORT_DATA__*/");
        assertThat(md + html).doesNotContain("Ornek-Sifre-9", "eyJa.eyJb.cc");
        assertThat(history.resolve("20990101-000000").resolve(ReportWriter.HTML)).exists();
        assertThat(Files.readString(history.resolve("INDEX.md"))).contains("20990101-000000");
    }

    private static ScenarioRun run(String id, String endpoint) {
        return new ScenarioRun(id, id + " senaryosu", "amaç", "ön koşul", endpoint, "beklenen", "P1", "Ornek", "metot");
    }
}
