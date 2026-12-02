package com.dogus.vacation.apitest.support;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Bir senaryonun koşu kaydı: üst bilgiler, gönderilen istekler, oluşturulan test kayıtları, sonuç.
 * {@link ApiScenarioExtension} doldurur, {@link ReportWriter} yazar.
 */
public final class ScenarioRun {

    private final String id;
    private final String name;
    private final String purpose;
    private final String preconditions;
    private final String endpoint;
    private final String expected;
    private final String priority;
    private final String module;
    private final String testMethod;
    private final OffsetDateTime startedAt = OffsetDateTime.now(ApiTestSettings.ZONE);
    private final List<Exchange> exchanges = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();
    private Outcome outcome;
    private String failure;
    private String observation;
    private long durationMs;

    ScenarioRun(String id, String name, String purpose, String preconditions, String endpoint, String expected,
                String priority, String module, String testMethod) {
        this.id = id;
        this.name = name;
        this.purpose = purpose;
        this.preconditions = preconditions;
        this.endpoint = endpoint;
        this.expected = expected;
        this.priority = priority;
        this.module = module;
        this.testMethod = testMethod;
    }

    static ScenarioRun of(Scenario scenario, String module, String testMethod) {
        return new ScenarioRun(scenario.id(), scenario.name(), scenario.purpose(), scenario.preconditions(),
                scenario.endpoint(), scenario.expected(), scenario.priority().name(), module, testMethod);
    }

    void addExchange(Exchange exchange) {
        exchanges.add(exchange);
    }

    /** Dokümantasyondan sapma veya dikkat çekilmesi gereken bir durum; sonucu değiştirmez. */
    public void addNote(String note) {
        notes.add(Masking.text(note));
    }

    /**
     * Senaryoyu GÖZLEM / KARAR BEKLİYOR olarak işaretler: istek gönderilir ve gerçek cevap kaydedilir,
     * ama beklenen davranış belirsiz olduğu için PASS veya FAIL verilmez.
     */
    public void markObservation(String explanation) {
        this.observation = Masking.text(explanation);
    }

    void finish(Outcome result, String failureMessage, long elapsedMs) {
        this.outcome = (result == Outcome.PASS && observation != null) ? Outcome.OBSERVATION : result;
        this.failure = Masking.text(failureMessage);
        this.durationMs = elapsedMs;
    }

    /** Raporun "Gerçek sonuç" sütunu: asıl isteklerin (hazırlık değil) gerçek HTTP kodları. */
    public String actualSummary() {
        List<Exchange> main = mainExchanges();
        if (main.isEmpty()) {
            return outcome == Outcome.BLOCKED ? "İstek gönderilmedi" : "—";
        }
        return String.join(", ", main.stream().map(e -> e.method() + " " + e.path() + " → " + e.actualStatus()).toList());
    }

    public List<Exchange> mainExchanges() {
        return exchanges.stream().filter(e -> !e.setup()).toList();
    }

    public String id() { return id; }
    public String name() { return name; }
    public String purpose() { return purpose; }
    public String preconditions() { return preconditions; }
    public String endpoint() { return endpoint; }
    public String expected() { return expected; }
    public String priority() { return priority; }
    public String module() { return module; }
    public String testMethod() { return testMethod; }
    public OffsetDateTime startedAt() { return startedAt; }
    public List<Exchange> exchanges() { return List.copyOf(exchanges); }
    public List<String> notes() { return List.copyOf(notes); }
    public Outcome outcome() { return outcome; }
    public String failure() { return failure; }
    public String observation() { return observation; }
    public long durationMs() { return durationMs; }
}
