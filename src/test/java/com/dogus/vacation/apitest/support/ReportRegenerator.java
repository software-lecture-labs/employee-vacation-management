package com.dogus.vacation.apitest.support;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.Map;
import java.util.stream.Stream;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Bir koşunun kaydedilmiş sonuçlarından ({@code api-test-history/<koşuNo>/results.json}) raporları yeniden üretir.
 * <b>Yeni HTTP isteği göndermez, veritabanına bağlanmaz, sonuçları yeniden hesaplamaz</b>; yalnızca rapor biçimini
 * ve senaryo açıklamalarını (test kodundan) günceller. İlk çalıştırmada özgün sonuç dosyası
 * {@code results.original.json} adıyla korunur.
 *
 * <pre>
 * ./mvnw spring-boot:test-run "-Dspring-boot.run.main-class=com.dogus.vacation.apitest.support.ReportRegenerator" "-Dspring-boot.run.arguments=20261202-210019"
 * </pre>
 * Koşu numarası verilmezse geçmişteki en son koşu kullanılır.
 */
public final class ReportRegenerator {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private ReportRegenerator() {
    }

    public static void main(String[] args) throws IOException {
        Path history = ApiTestSettings.historyDir();
        String runId = args.length > 0 && !args[0].isBlank() ? args[0] : latestRun(history);
        Path runDir = history.resolve(runId);
        Path original = runDir.resolve("results.original.json");
        Path results = runDir.resolve(ReportWriter.JSON_FILE);
        if (!Files.exists(original)) {
            Files.copy(results, original, StandardCopyOption.COPY_ATTRIBUTES);
        }
        Map<String, Object> model = JSON.readValue(Files.readString(original, StandardCharsets.UTF_8),
                new TypeReference<Map<String, Object>>() { });
        model.put("regeneratedAt", OffsetDateTime.now(ApiTestSettings.ZONE).format(ReportWriter.TIME));
        ReportEnricher.enrich(model);

        Path reportDir = ApiTestSettings.reportDir();
        ReportRenderer.render(model, reportDir);
        for (String file : new String[] {ReportWriter.HTML, ReportWriter.MARKDOWN, ReportWriter.JSON_FILE}) {
            Files.copy(reportDir.resolve(file), runDir.resolve(file), StandardCopyOption.REPLACE_EXISTING);
        }
        System.out.println("RAPOR YENİDEN ÜRETİLDİ — koşu " + runId + ", senaryo " + ((java.util.List<?>) model.get("scenarios")).size()
                + "; hedef: " + reportDir + " ve " + runDir);
    }

    private static String latestRun(Path history) throws IOException {
        try (Stream<Path> dirs = Files.list(history)) {
            return dirs.filter(Files::isDirectory)
                    .filter(d -> Files.exists(d.resolve(ReportWriter.JSON_FILE)))
                    .map(d -> d.getFileName().toString())
                    .max(Comparator.naturalOrder())
                    .orElseThrow(() -> new IllegalStateException("Geçmişte koşu bulunamadı: " + history));
        }
    }
}
