package com.dogus.vacation.apitest.support;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

/**
 * Gerçek HTTP API testlerinin ayarları. Değerler sistem özelliklerinden ({@code -Dapi.*}) veya ortam
 * değişkenlerinden okunur; gizli değerler hiçbir yere yazılmaz.
 *
 * <ul>
 *   <li>{@code api.baseUrl} — hedef uygulama; varsayılan {@code http://localhost:8080}</li>
 *   <li>{@code api.run} — {@code true} verilmezse hiçbir istek gönderilmez, bütün senaryolar BLOCKED olur</li>
 *   <li>{@code api.allowLocalOnly} — varsayılan {@code true}: yalnızca localhost hedefine istek gönderilir</li>
 *   <li>{@code QA_OPERATOR_EMAIL} / {@code QA_OPERATOR_PASSWORD} — kalıcı QA İK (test operatörü)</li>
 *   <li>{@code QA_BOOTSTRAP_HR_EMAIL} / {@code DEMO_PASSWORD} — QA operatör henüz yoksa onu bir kez
 *       oluşturacak mevcut İK hesabı</li>
 *   <li>{@code QA_SECOND_HR_EMAIL} / {@code QA_SECOND_HR_PASSWORD} — ikinci QA İK (onaylanırsa)</li>
 * </ul>
 * Gizli değerler ortam değişkeninden, yoksa proje kökündeki {@code .env}'den okunur; hiçbir dosyaya yazılmaz.
 */
public final class ApiTestSettings {

    public static final ZoneId ZONE = ZoneId.of("Europe/Istanbul");

    private static final String RUN_ID =
            LocalDateTime.now(ZONE).format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss"));

    private ApiTestSettings() {
    }

    /** Koşu numarası; test kayıtları {@code QA-<koşuNo>} önekiyle adlandırılır. */
    public static String runId() {
        return RUN_ID;
    }

    public static String baseUrl() {
        return System.getProperty("api.baseUrl", "http://localhost:8080");
    }

    public static boolean runEnabled() {
        return Boolean.parseBoolean(System.getProperty("api.run", "false"));
    }

    public static boolean localOnly() {
        return Boolean.parseBoolean(System.getProperty("api.allowLocalOnly", "true"));
    }

    public static Path projectDir() {
        return Path.of(System.getProperty("api.projectDir", System.getProperty("user.dir")));
    }

    public static Path reportDir() {
        return projectDir().resolve("target").resolve("api-test-report");
    }

    /** Geçmiş raporlar {@code target/} dışında tutulur; {@code mvn clean} silmez. */
    public static Path historyDir() {
        return projectDir().resolve("api-test-history");
    }

    /** Test kullanıcılarının bağlandığı kalıcı QA departmanı; bir kez oluşturulur, sonra adıyla bulunur. */
    public static final String QA_DEPARTMENT = "QA Otomasyon Departmanı";

    public static String bootstrapHrEmail() {
        return setting("QA_BOOTSTRAP_HR_EMAIL").orElse("zeynep.aydin@demo.local");
    }

    /**
     * Mevcut İK hesabının şifresi. Yalnızca QA operatör hesabı henüz yokken (ilk koşuda) kullanılır.
     */
    public static Optional<String> bootstrapHrPassword() {
        return secret("DEMO_PASSWORD");
    }

    /** Kalıcı QA İK (test operatörü) hesabının e-postası; koşular arasında aynı kalır. */
    public static String operatorEmail() {
        return setting("QA_OPERATOR_EMAIL").orElse("qa.operator" + QaData.EMAIL_DOMAIN);
    }

    /** Kalıcı QA İK hesabının şifresi; kullanıcı belirler ({@code .env}: {@code QA_OPERATOR_PASSWORD}). */
    public static Optional<String> operatorPassword() {
        return secret("QA_OPERATOR_PASSWORD");
    }

    /** İkinci QA İK (yalnızca {@code -Dapi.secondHr=true} ile etkinleşen senaryolar için). */
    public static String secondHrEmail() {
        return setting("QA_SECOND_HR_EMAIL").orElse("qa.hr2" + QaData.EMAIL_DOMAIN);
    }

    public static Optional<String> secondHrPassword() {
        return secret("QA_SECOND_HR_PASSWORD");
    }

    /** Ortam değişkeni, sistem özelliği veya {@code .env}'deki gizli değer; {@link Masking}'e kaydedilir. */
    private static Optional<String> secret(String name) {
        Optional<String> value = setting(name).or(() -> fromDotEnv(name));
        value.ifPresent(Masking::registerSecret);
        return value;
    }

    /**
     * Değerin kendisini döndürmeden uzunluğunu verir (ön kontrol için): ortam değişkeni veya {@code .env}.
     *
     * @return bayt cinsinden uzunluk; tanımlı değilse boş
     */
    static Optional<Integer> byteLength(String name) {
        return setting(name).or(() -> fromDotEnv(name))
                .map(value -> value.getBytes(java.nio.charset.StandardCharsets.UTF_8).length);
    }

    private static Optional<String> setting(String name) {
        String value = System.getProperty(name, System.getenv(name));
        return (value == null || value.isBlank()) ? Optional.empty() : Optional.of(value.strip());
    }

    /** Yalnızca istenen anahtarın satırı okunur; dosyanın geri kalanı belleğe alınmaz. */
    private static Optional<String> fromDotEnv(String key) {
        Path env = projectDir().resolve(".env");
        if (!Files.isRegularFile(env)) {
            return Optional.empty();
        }
        try (var lines = Files.lines(env, StandardCharsets.UTF_8)) {
            return lines.filter(line -> line.startsWith(key + "="))
                    .map(line -> line.substring(key.length() + 1).strip())
                    .filter(value -> !value.isEmpty())
                    .findFirst();
        } catch (IOException e) {
            return Optional.empty();
        }
    }
}
