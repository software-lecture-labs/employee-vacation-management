package com.dogus.vacation.apitest.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Bir test metodunun karşılık geldiği senaryo ({@code API_TEST_ANALYSIS.md}, bölüm 9).
 * Rapordaki ID, ad, amaç, ön koşul ve endpoint bilgileri buradan gelir.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface Scenario {

    /** Analizdeki senaryo kimliği, ör. {@code AUTH-01}. */
    String id();

    /** Rapordaki kategori. */
    Category category();

    /**
     * Senaryonun doğruladığı gereksinim veya iş kuralı kodları ({@code docs/REQUIREMENTS.md}: FR, BR, NFR, T),
     * kodda bir BR kodu olmayan kurallar için kuralın uygulandığı sınıf.
     */
    String rule();

    /**
     * Yalnızca onay kapısı nedeniyle çalıştırılmayabilecek senaryolar için: test metodundaki adımların sırası.
     * Çalışan senaryolarda adımlar gerçek isteklerden alınır.
     */
    String[] plannedSteps() default {};

    /** Senaryonun kısa adı. */
    String name();

    /** Testin neyi kanıtladığı. */
    String purpose();

    /** Test başlamadan önce sağlanması gerekenler. */
    String preconditions() default "";

    /** Denenen asıl istek, ör. {@code POST /api/auth/login}. Rapordaki endpoint gruplaması buna göre yapılır. */
    String endpoint();

    /** Beklenen sonucun kısa tanımı (HTTP kodu ve cevap). */
    String expected();

    Priority priority() default Priority.P1;

    /** Öncelik: P1 kritik akış/güvenlik, P2 önemli kural, P3 sınır değer. */
    enum Priority { P1, P2, P3 }
}
