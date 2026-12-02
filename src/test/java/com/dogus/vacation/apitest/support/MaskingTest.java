package com.dogus.vacation.apitest.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

/** Rapora giden metinlerde gizli değerlerin görünmediğini doğrular; ağ ve veritabanı kullanmaz. */
class MaskingTest {

    @Test
    void passwordAndTokenFieldsAreMaskedInJsonBodies() {
        String masked = Masking.body("""
                {"email":"qa@qa-test.local","password":"Gizli-Sifre-1","currentPassword":"Eski-1",
                 "newPassword":"Yeni-1","accessToken":"abc.def.ghi","employee":{"id":5}}""");

        assertThat(masked).contains("qa@qa-test.local", "\"id\" : 5")
                .doesNotContain("Gizli-Sifre-1", "Eski-1", "Yeni-1", "abc.def.ghi");
    }

    @Test
    void authorizationHeaderKeepsOnlyTheScheme() {
        Map<String, String> masked = Masking.headers(Map.of("Authorization", "Bearer eyJhbGciOi.eyJzdWIi.c2lnbmF0dXJl",
                "Content-Type", "application/json"));

        assertThat(masked).containsEntry("Authorization", "Bearer ***")
                .containsEntry("Content-Type", "application/json");
    }

    @Test
    void jwtsConnectionStringsAndRegisteredSecretsAreMaskedInAnyText() {
        Masking.registerSecret("kayitli-gizli-deger");

        String masked = Masking.text("token eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiI1In0.abc-_123 url "
                + "jdbc:postgresql://host:5432/postgres?sslmode=require değer kayitli-gizli-deger");

        assertThat(masked).doesNotContain("eyJ", "jdbc:", "kayitli-gizli-deger");
    }

    @Test
    void nonJsonBodiesAreLeftReadable() {
        assertThat(Masking.body("{bozuk json")).isEqualTo("{bozuk json");
    }
}
