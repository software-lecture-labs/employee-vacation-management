package com.dogus.vacation.infrastructure.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger UI'da ({@code /swagger-ui.html}) görünen API bilgileri ve Bearer token girişi.
 *
 * <p>Genel açıklama ({@link #DESCRIPTION}) giriş adımlarını, rolleri, hata biçimini ve durum
 * kodlarını anlatır; endpoint'lerin örnekleri her modülün {@code api/docs} arayüzlerindedir.
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    static final String BEARER_SCHEME = "bearerAuth";

    /** Swagger UI'ın ilk ekranında görünen genel açıklama (Markdown). */
    static final String DESCRIPTION = """
            Çalışan izin talebi, onay, iptal ve bakiye yönetimi.

            **Nasıl denenir**
            1. `POST /api/auth/login` ile giriş yapın (demo kullanıcıları README'de, "Demo Kullanıcıları").
            2. Cevaptaki `accessToken` değerini sağ üstteki **Authorize** düğmesine yapıştırın.
            3. Diğer bütün istekler `Authorization: Bearer <token>` başlığıyla gider. Token 60 dakika geçerlidir.

            **Roller:** `EMPLOYEE` kendi talepleri ve bakiyesi; `MANAGER` ekibinin taleplerine karar verir;
            `HR` çalışan, departman, izin türü, hak ediş ve şirket izin geçmişi. Yetkisiz rol 403 alır.

            **Hata biçimi:** bütün hatalar aynı JSON'dur:
            `{ "timestamp", "status", "code", "message", "path", "fieldErrors" }`. İstemci `code` alanına bakar.

            **Durum kodları:** 200 başarılı · 201 kayıt oluştu (`Location` başlığı) · 400 doğrulama ·
            401 token yok/geçersiz veya hatalı giriş · 403 yetki yok · 404 kayıt yok ·
            409 durum çatışması veya eşzamanlı güncelleme · 422 iş kuralı (ör. yetersiz bakiye).

            Listeler sayfalıdır (`page`, `size`; varsayılan 20, en fazla 100). Sağlık kontrolü: `GET /actuator/health`.
            """;

    @Bean
    public OpenAPI employeeVacationOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("Employee Vacation Management API")
                        .description(DESCRIPTION)
                        .version("v1"))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("POST /api/auth/login cevabındaki accessToken")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }
}
