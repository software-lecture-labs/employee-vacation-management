package com.dogus.vacation.apitest.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Bir senaryodaki tek bir HTTP isteği ve gerçek cevabı. Bütün metinler {@link Masking}'den geçmiş
 * olarak saklanır. {@code setup} adımları ön koşul hazırlığıdır; senaryonun asıl isteği değildir.
 */
public final class Exchange {

    /** Cevap üzerinde yapılan bir kontrol: ne beklendi, ne geldi, tuttu mu. */
    public record Check(String description, String expected, String actual, boolean passed) {
    }

    private final String step;
    private final boolean setup;
    private final String method;
    private final String path;
    private final Map<String, String> requestHeaders;
    private final String requestBody;
    private final Integer expectedStatus;
    private final int actualStatus;
    private final Map<String, String> responseHeaders;
    private final String responseBody;
    private final long durationMs;
    private final List<Check> checks = new ArrayList<>();

    Exchange(String step, boolean setup, String method, String path, Map<String, String> requestHeaders,
             String requestBody, Integer expectedStatus, int actualStatus, Map<String, String> responseHeaders,
             String responseBody, long durationMs) {
        this.step = step;
        this.setup = setup;
        this.method = method;
        this.path = path;
        this.requestHeaders = Map.copyOf(requestHeaders);
        this.requestBody = requestBody;
        this.expectedStatus = expectedStatus;
        this.actualStatus = actualStatus;
        this.responseHeaders = Map.copyOf(responseHeaders);
        this.responseBody = responseBody;
        this.durationMs = durationMs;
    }

    void addCheck(Check check) {
        checks.add(check);
    }

    public String step() { return step; }
    public boolean setup() { return setup; }
    public String method() { return method; }
    public String path() { return path; }
    public Map<String, String> requestHeaders() { return requestHeaders; }
    public String requestBody() { return requestBody; }
    public Integer expectedStatus() { return expectedStatus; }
    public int actualStatus() { return actualStatus; }
    public Map<String, String> responseHeaders() { return responseHeaders; }
    public String responseBody() { return responseBody; }
    public long durationMs() { return durationMs; }
    public List<Check> checks() { return List.copyOf(checks); }
}
