package com.dogus.vacation.apitest.support;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.regex.Pattern;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Rapora giden her metni maskeler: şifre alanları, token'lar, {@code Authorization} başlığı ve
 * koşu sırasında öğrenilen gizli değerler. Rapor yazılmadan önce her istek/cevap buradan geçer.
 */
public final class Masking {

    public static final String MASK = "***";

    private static final Set<String> SECRET_FIELDS =
            Set.of("password", "currentpassword", "newpassword", "accesstoken", "token", "secret");
    private static final Set<String> SECRET_HEADERS = Set.of("authorization", "cookie", "set-cookie");
    /** JWT biçimindeki her değer (üç base64url parçası). */
    private static final Pattern JWT = Pattern.compile("eyJ[\\w-]+\\.[\\w-]+\\.[\\w-]+");
    /** jdbc adresi veya kullanıcı:şifre içeren bağlantı adresleri. */
    private static final Pattern CONNECTION = Pattern.compile("(jdbc:[^\\s\"']+|postgres(ql)?://[^\\s\"']+)");

    private static final Set<String> SECRETS = new CopyOnWriteArraySet<>();
    private static final JsonMapper JSON = JsonMapper.builder().build();

    private Masking() {
    }

    /** Koşu sırasında kullanılan bir gizli değeri (şifre, token) kaydeder; her metinde gizlenir. */
    public static void registerSecret(String secret) {
        if (secret != null && secret.length() >= 4) {
            SECRETS.add(secret);
        }
    }

    public static Map<String, String> headers(Map<String, String> headers) {
        Map<String, String> masked = new LinkedHashMap<>();
        headers.forEach((name, value) -> masked.put(name,
                SECRET_HEADERS.contains(name.toLowerCase()) ? maskAuthorization(value) : text(value)));
        return masked;
    }

    /** JSON gövdesinde gizli alanları, diğer metinlerde bilinen gizli değerleri maskeler. */
    public static String body(String body) {
        if (body == null || body.isBlank()) {
            return body;
        }
        String result = body;
        String trimmed = body.strip();
        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
            try {
                JsonNode tree = JSON.readTree(trimmed);
                maskFields(tree);
                result = JSON.writerWithDefaultPrettyPrinter().writeValueAsString(tree);
            } catch (RuntimeException notJson) {
                result = body;
            }
        }
        return text(result);
    }

    public static String text(String value) {
        if (value == null) {
            return null;
        }
        String result = JWT.matcher(value).replaceAll(MASK);
        result = CONNECTION.matcher(result).replaceAll(MASK);
        List<String> secrets = SECRETS.stream().sorted(Comparator.comparingInt(String::length).reversed()).toList();
        for (String secret : secrets) {
            result = result.replace(secret, MASK);
        }
        return result;
    }

    private static String maskAuthorization(String value) {
        if (value == null) {
            return null;
        }
        int space = value.indexOf(' ');
        return space > 0 ? value.substring(0, space) + " " + MASK : MASK;
    }

    private static void maskFields(JsonNode node) {
        if (node instanceof ObjectNode object) {
            for (String name : List.copyOf(object.propertyNames())) {
                if (SECRET_FIELDS.contains(name.toLowerCase()) && !object.get(name).isNull()) {
                    object.put(name, MASK);
                } else {
                    maskFields(object.get(name));
                }
            }
        } else if (node != null && node.isArray()) {
            node.forEach(Masking::maskFields);
        }
    }
}
