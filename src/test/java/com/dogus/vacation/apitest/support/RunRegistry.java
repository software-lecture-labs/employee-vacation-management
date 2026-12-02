package com.dogus.vacation.apitest.support;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Koşu genelindeki kayıt defteri: senaryo sonuçları, testlerin oluşturduğu kayıtlar ve o an
 * çalışan senaryo. Testler sıralı çalışır; o anki senaryo tek bir alanda tutulur.
 */
public final class RunRegistry {

    /**
     * Testlerin veritabanında oluşturduğu kayıt (API cevabındaki id ile).
     *
     * @param type       kayıt türü (Çalışan, Departman, İzin türü, İzin talebi ...)
     * @param id         API'nin döndüğü id
     * @param label      ayırt edici ad veya e-posta
     * @param scenarioId kaydı oluşturan senaryo; koşu geneli hazırlıkta {@code RUN-SETUP}
     */
    public record CreatedRecord(String type, Long id, String label, String scenarioId, OffsetDateTime createdAt) {
    }

    /**
     * Koşuda kullanılan bir QA hesabı (rol bazında özet için).
     *
     * @param role  rol
     * @param id    çalışan id'si
     * @param label görünen ad ve e-posta
     * @param state "oluşturuldu" veya "yeniden kullanıldı"
     */
    public record QaAccount(String role, Long id, String label, String state) {
    }

    public static final String RUN_SETUP = "RUN-SETUP";
    private static final java.util.Map<Long, QaAccount> ACCOUNTS = new java.util.concurrent.ConcurrentHashMap<>();

    private static final List<ScenarioRun> RUNS = new CopyOnWriteArrayList<>();
    private static final List<CreatedRecord> RECORDS = new CopyOnWriteArrayList<>();
    private static final List<String> RUN_NOTES = new CopyOnWriteArrayList<>();
    private static volatile ScenarioRun current;
    private static final OffsetDateTime STARTED_AT = OffsetDateTime.now(ApiTestSettings.ZONE);

    private RunRegistry() {
    }

    static void start(ScenarioRun run) {
        current = run;
    }

    static void finish(ScenarioRun run) {
        RUNS.add(run);
        current = null;
    }

    public static Optional<ScenarioRun> current() {
        return Optional.ofNullable(current);
    }

    public static void recordCreated(String type, Long id, String label) {
        recordCreated(type, id, label, current().map(ScenarioRun::id).orElse(RUN_SETUP));
    }

    public static void recordCreated(String type, Long id, String label, String scenario) {
        RECORDS.add(new CreatedRecord(type, id, Masking.text(label), scenario, OffsetDateTime.now(ApiTestSettings.ZONE)));
    }

    /** Kullanılan QA hesabını kaydeder; aynı hesap bir kez listelenir, "oluşturuldu" bilgisi korunur. */
    public static void recordAccount(String role, Long id, String label, boolean created) {
        ACCOUNTS.merge(id, new QaAccount(role, id, Masking.text(label), created ? "oluşturuldu" : "yeniden kullanıldı"),
                (old, fresh) -> "oluşturuldu".equals(old.state()) ? old : fresh);
    }

    public static List<QaAccount> accounts() {
        return ACCOUNTS.values().stream().sorted(java.util.Comparator.comparing(QaAccount::role)
                .thenComparing(QaAccount::id)).toList();
    }

    /** Koşunun geneline ait not (ör. aktif İK sayısının değiştiği); raporun başında listelenir. */
    public static void addRunNote(String note) {
        if (!RUN_NOTES.contains(note)) {
            RUN_NOTES.add(Masking.text(note));
        }
    }

    public static List<ScenarioRun> runs() {
        return List.copyOf(RUNS);
    }

    public static List<CreatedRecord> records() {
        return List.copyOf(RECORDS);
    }

    public static List<String> runNotes() {
        return List.copyOf(RUN_NOTES);
    }

    public static OffsetDateTime startedAt() {
        return STARTED_AT;
    }
}
