package com.dogus.vacation.apitest.support;

/** Bir senaryonun sonucu. */
public enum Outcome {
    /** Gerçek istek gönderildi, beklenen sonuç alındı. */
    PASS("PASS"),
    /** Gerçek istek gönderildi, sonuç beklenenden farklı. */
    FAIL("FAIL"),
    /** Senaryo çalıştırılamadı: onay bekliyor, ön koşul sağlanamadı veya API'ye ulaşılamadı. */
    BLOCKED("BLOCKED"),
    /** İstek gönderildi ve gerçek cevap kaydedildi; beklenen davranış iş kuralı olarak belirsiz. */
    OBSERVATION("GÖZLEM / KARAR BEKLİYOR");

    private final String label;

    Outcome(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
