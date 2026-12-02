package com.dogus.vacation.apitest.support;

import java.net.ConnectException;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import io.restassured.RestAssured;
import io.restassured.config.EncoderConfig;
import io.restassured.config.RestAssuredConfig;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import io.restassured.specification.RequestSpecification;
import org.opentest4j.TestAbortedException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Gerçek bir HTTP isteği. Gönderilmeden önce iki güvenlik kontrolü yapılır: {@code -Dapi.run=true}
 * verilmiş olmalı ve hedef (varsayılan olarak) yalnızca localhost olmalıdır. İstek ve gerçek cevap
 * maskelenerek o anki senaryoya kaydedilir.
 *
 * <pre>{@code
 * ApiResponse res = ApiRequest.post("/api/auth/login")
 *         .json(Map.of("email", email, "password", password))
 *         .step("Geçerli bilgilerle giriş")
 *         .expect(200)
 *         .send();
 * }</pre>
 */
public final class ApiRequest {

    static final String REQUESTS_DISABLED =
            "Gerçek HTTP istekleri kapalı: koşu -Dapi.run=true verilmeden başlatıldı.";

    private static final Set<String> LOCAL_HOSTS = Set.of("localhost", "127.0.0.1", "[::1]", "::1");
    private static final Set<String> REPORTED_RESPONSE_HEADERS =
            Set.of("content-type", "location", "www-authenticate");
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final RestAssuredConfig CONFIG = RestAssuredConfig.config()
            .encoderConfig(EncoderConfig.encoderConfig()
                    .defaultCharsetForContentType("UTF-8", ContentType.JSON)
                    .appendDefaultContentCharsetToContentTypeIfUndefined(false));

    private final String method;
    private final String path;
    private final Map<String, Object> query = new LinkedHashMap<>();
    private final Map<String, String> headers = new LinkedHashMap<>();
    private String body;
    private String step;
    private boolean setup;
    private Integer expectedStatus;
    private boolean qaCaller;

    private ApiRequest(String method, String path) {
        this.method = method;
        this.path = path;
        headers.put("Accept", "application/json");
    }

    public static ApiRequest get(String path) { return new ApiRequest("GET", path); }
    public static ApiRequest post(String path) { return new ApiRequest("POST", path); }
    public static ApiRequest put(String path) { return new ApiRequest("PUT", path); }
    public static ApiRequest delete(String path) { return new ApiRequest("DELETE", path); }

    /** {@code Authorization: Bearer <token>}; token raporda maskelenir. */
    public ApiRequest as(String token) {
        if (token != null) {
            Masking.registerSecret(token);
            headers.put("Authorization", "Bearer " + token);
        }
        return this;
    }

    public ApiRequest as(QaUser user) {
        qaCaller = true;
        return as(user.token());
    }

    public ApiRequest header(String name, String value) {
        headers.put(name, value);
        return this;
    }

    public ApiRequest query(String name, Object value) {
        if (value != null) {
            query.put(name, value);
        }
        return this;
    }

    /** Gövdeyi JSON'a çevirir ve {@code Content-Type: application/json} ekler. */
    public ApiRequest json(Object value) {
        this.body = JSON.writeValueAsString(value);
        headers.put("Content-Type", "application/json");
        return this;
    }

    /** Gövdeyi olduğu gibi gönderir (bozuk JSON, farklı içerik tipi denemeleri için). */
    public ApiRequest rawBody(String rawBody, String contentType) {
        this.body = rawBody;
        headers.put("Content-Type", contentType);
        return this;
    }

    /** Rapordaki adım açıklaması. */
    public ApiRequest step(String description) {
        this.step = description;
        return this;
    }

    /** Ön koşul hazırlığı: beklenen kod gelmezse senaryo FAIL değil BLOCKED olur. */
    public ApiRequest setup() {
        this.setup = true;
        return this;
    }

    public ApiRequest expect(int status) {
        this.expectedStatus = status;
        return this;
    }

    public ApiResponse send() {
        guard();
        MutationGuard.check(method, path, query, body, qaCaller).ifPresent(reason -> {
            throw new TestAbortedException("Güvenlik koruması isteği gönderilmeden durdurdu: " + reason
                    + " (" + method + " " + path + ")");
        });
        RequestSpecification spec = RestAssured.given()
                .config(CONFIG)
                .baseUri(ApiTestSettings.baseUrl())
                .headers(headers);
        query.forEach(spec::queryParam);
        if (body != null) {
            spec.body(body);
        } else {
            spec.noContentType(); // gövdesiz istekte REST Assured varsayılan text/plain eklemesin (gerçek istemciler göndermez)
        }
        long start = System.nanoTime();
        Response response;
        try {
            response = spec.request(method, path);
        } catch (RuntimeException e) {
            if (rootCause(e) instanceof ConnectException) {
                throw new TestAbortedException("API'ye ulaşılamadı (" + ApiTestSettings.baseUrl()
                        + "): uygulama çalışmıyor olabilir.");
            }
            throw e;
        }
        long elapsedMs = (System.nanoTime() - start) / 1_000_000;

        Map<String, String> responseHeaders = new LinkedHashMap<>();
        response.getHeaders().asList().stream()
                .filter(h -> REPORTED_RESPONSE_HEADERS.contains(h.getName().toLowerCase()))
                .forEach(h -> responseHeaders.put(h.getName(), h.getValue()));
        String responseBody = response.asString();

        Exchange exchange = new Exchange(
                step == null ? method + " " + path : step, setup, method, pathWithQuery(),
                Masking.headers(headers), Masking.body(body), expectedStatus, response.statusCode(),
                Masking.headers(responseHeaders), Masking.body(responseBody), elapsedMs);
        RunRegistry.current().ifPresent(run -> run.addExchange(exchange));
        ApiResponse result = new ApiResponse(exchange, response.statusCode(), responseBody, responseHeaders);

        if (expectedStatus != null && expectedStatus != response.statusCode()) {
            String message = exchange.step() + ": beklenen HTTP " + expectedStatus + ", gelen HTTP "
                    + response.statusCode() + result.errorSummary();
            if (setup) {
                throw new TestAbortedException("Ön koşul sağlanamadı — " + message);
            }
            throw new AssertionError(message);
        }
        return result;
    }

    private void guard() {
        if (!ApiTestSettings.runEnabled()) {
            throw new TestAbortedException(REQUESTS_DISABLED);
        }
        String host = URI.create(ApiTestSettings.baseUrl()).getHost();
        if (ApiTestSettings.localOnly() && (host == null || !LOCAL_HOSTS.contains(host.toLowerCase()))) {
            throw new TestAbortedException("Hedef localhost değil (" + host
                    + "); yalnızca yerel uygulamaya istek gönderilir (-Dapi.allowLocalOnly).");
        }
    }

    private String pathWithQuery() {
        if (query.isEmpty()) {
            return path;
        }
        return path + "?" + query.entrySet().stream()
                .map(e -> e.getKey() + "=" + e.getValue())
                .collect(Collectors.joining("&"));
    }

    private static Throwable rootCause(Throwable e) {
        Throwable cause = e;
        while (cause.getCause() != null && cause.getCause() != cause) {
            cause = cause.getCause();
        }
        return cause;
    }
}
