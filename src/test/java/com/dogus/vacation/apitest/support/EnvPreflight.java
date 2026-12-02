package com.dogus.vacation.apitest.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Gerçek koşudan önce ortam değişkenlerinin ({@code .env} veya ortam) durumunu denetler. Değerler hiçbir
 * zaman okunup yazılmaz; yalnızca tanımlı olup olmadığı ve uzunluk kuralı raporlanır. Sonuç her raporun
 * "Koşu notları" bölümüne eklenir; {@code -Dapi.run=true} verilmeden de (ağsız) görülebilir.
 */
public final class EnvPreflight {

    private EnvPreflight() {
    }

    public static List<String> report() {
        List<String> lines = new ArrayList<>();
        lines.add(line("JWT_SECRET", ApiTestSettings.byteLength("JWT_SECRET"), 32, Integer.MAX_VALUE,
                "uygulamanın açılması için gerekli (en az 32 bayt)"));
        lines.add(line("QA_OPERATOR_PASSWORD", ApiTestSettings.byteLength("QA_OPERATOR_PASSWORD"), 8, 72,
                "kalıcı QA İK ve yıllık fikstürlerin şifresi (8–72 karakter)"));
        lines.add(line("DEMO_PASSWORD", ApiTestSettings.byteLength("DEMO_PASSWORD"), 1, Integer.MAX_VALUE,
                "yalnızca QA operatör hesabı henüz yoksa (ilk koşu) gerekli"));
        for (String db : List.of("DB_URL", "DB_USERNAME", "DB_PASSWORD")) {
            lines.add(line(db, ApiTestSettings.byteLength(db), 1, Integer.MAX_VALUE, "uygulamanın veritabanı bağlantısı"));
        }
        Optional<Integer> profile = ApiTestSettings.byteLength("SPRING_PROFILES_ACTIVE");
        lines.add("Ön kontrol — SPRING_PROFILES_ACTIVE: " + (profile.isEmpty()
                ? "tanımlı değil ✔ (profilsiz başlatma: demo verisi yükleyicisi çalışmaz)"
                : "TANIMLI ⚠ — uygulama profilsiz başlatılmalı; dev/local profili demo verisi yükleyicisini açar"));
        lines.add("Ön kontrol — ikinci QA İK: " + (Boolean.getBoolean(RequiresSecondQaHr.PROPERTY)
                ? "açık (-Dapi.secondHr=true)" : "kapalı ✔ (APR-01 ve APR-06 BLOCKED, ikinci hesap oluşturulmaz)"));
        return lines;
    }

    private static String line(String name, Optional<Integer> length, int min, int max, String purpose) {
        String state;
        if (length.isEmpty()) {
            state = "EKSİK ⚠";
        } else if (length.get() < min || length.get() > max) {
            state = "TANIMLI ama kurala uymuyor ⚠";
        } else {
            state = "tanımlı ✔";
        }
        return "Ön kontrol — " + name + ": " + state + " (" + purpose + ")";
    }
}
