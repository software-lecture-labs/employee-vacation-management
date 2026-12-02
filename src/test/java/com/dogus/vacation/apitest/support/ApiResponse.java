package com.dogus.vacation.apitest.support;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Objects;

import io.restassured.path.json.JsonPath;
import io.restassured.path.json.config.JsonPathConfig;

/**
 * Gerçek HTTP cevabı. {@code expect...} metotları kontrolü rapora yazar ve tutmazsa
 * {@link AssertionError} fırlatır (senaryo FAIL olur).
 */
public final class ApiResponse {

    private final Exchange exchange;
    private final int status;
    private final String body;
    private final Map<String, String> headers;
    private JsonPath json;

    ApiResponse(Exchange exchange, int status, String body, Map<String, String> headers) {
        this.exchange = exchange;
        this.status = status;
        this.body = body;
        this.headers = headers;
    }

    public int status() {
        return status;
    }

    public String body() {
        return body;
    }

    public String header(String name) {
        return headers.entrySet().stream()
                .filter(e -> e.getKey().equalsIgnoreCase(name))
                .map(Map.Entry::getValue)
                .findFirst().orElse(null);
    }

    public JsonPath json() {
        if (json == null) {
            json = new JsonPath(body == null || body.isBlank() ? "{}" : body)
                    .using(new JsonPathConfig(JsonPathConfig.NumberReturnType.BIG_DECIMAL));
        }
        return json;
    }

    public Long id(String path) {
        return json().getLong(path);
    }

    /** JSON alanı beklenen değere eşit olmalı (karşılaştırma metin olarak yapılır). */
    public ApiResponse expectField(String path, Object expected) {
        Object actual = safeGet(path);
        boolean ok = Objects.equals(String.valueOf(expected), String.valueOf(actual));
        return check(path + " = " + expected, String.valueOf(expected), String.valueOf(actual), ok);
    }

    /** Sayısal alan beklenen değere eşit olmalı (ölçekten bağımsız: 3 = 3.0). */
    public ApiResponse expectNumber(String path, Number expected) {
        BigDecimal actual = number(path);
        BigDecimal wanted = new BigDecimal(String.valueOf(expected));
        return check(path + " = " + expected, wanted.toPlainString(), String.valueOf(actual),
                actual != null && actual.compareTo(wanted) == 0);
    }

    /** Sayısal alanın değeri; yoksa {@code null}. */
    public BigDecimal number(String path) {
        Object value = safeGet(path);
        return value == null ? null : new BigDecimal(String.valueOf(value));
    }

    public ApiResponse expectPresent(String path) {
        Object actual = safeGet(path);
        return check(path + " dolu", "dolu", String.valueOf(actual), actual != null);
    }

    public ApiResponse expectAbsent(String path) {
        Object actual = safeGet(path);
        return check(path + " yok", "yok", String.valueOf(actual), actual == null);
    }

    /** Ortak hata biçimindeki {@code code} alanı. */
    public ApiResponse expectErrorCode(String code) {
        return expectField("code", code);
    }

    public ApiResponse expectHeader(String name, String expectedValue) {
        String actual = header(name);
        return check(name + " başlığı = " + expectedValue, expectedValue, String.valueOf(actual),
                Objects.equals(expectedValue, actual));
    }

    /** Serbest kontrol: açıklama, beklenen, gerçek ve sonucu rapora yazılır. */
    public ApiResponse expectThat(String description, Object expected, Object actual, boolean passed) {
        return check(description, String.valueOf(expected), String.valueOf(actual), passed);
    }

    /** Hata cevabının kısa özeti (assert mesajlarında kullanılır). */
    String errorSummary() {
        Object code = safeGet("code");
        Object message = safeGet("message");
        return code == null ? "" : " (code=" + code + ", message=" + Masking.text(String.valueOf(message)) + ")";
    }

    private Object safeGet(String path) {
        try {
            return json().get(path);
        } catch (RuntimeException notJson) {
            return null;
        }
    }

    private ApiResponse check(String description, String expected, String actual, boolean ok) {
        exchange.addCheck(new Exchange.Check(description, Masking.text(expected), Masking.text(actual), ok));
        if (!ok) {
            throw new AssertionError(exchange.step() + ": " + description + " bekleniyordu, gelen: "
                    + Masking.text(actual));
        }
        return this;
    }
}
