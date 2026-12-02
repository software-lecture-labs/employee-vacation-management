package com.dogus.vacation.apitest.support;

/**
 * Senaryoların raporlardaki kategorisi. Yalnızca projede gerçekten test edilen alanlar vardır; sıra rapordaki
 * bölüm sırasıdır.
 */
public enum Category {
    AUTHENTICATION("Kimlik doğrulama ve profil",
            "Giriş (e-posta + şifre ile erişim anahtarı/JWT alma), profil görüntüleme ve şifre değiştirme."),
    AUTHORIZATION("Rol ve yetki kontrolleri",
            "Bir kullanıcının rolüne (EMPLOYEE, MANAGER, HR) göre hangi adreslere erişebildiği."),
    DEPARTMENT("Departman yönetimi", "İK'nın departman eklemesi."),
    EMPLOYEE("Çalışan yönetimi", "İK'nın çalışan eklemesi, e-posta tekilliği, pasife alma ve en az iki İK kuralı."),
    LEAVE_TYPE("İzin türü yönetimi", "Hazır izin türleri ve pasif yapılan türle talep açılamaması."),
    BALANCE("İzin bakiyesi ve yıllık hak ediş", "Bakiye görüntüleme yetkileri ve yıllık hak ediş çalıştırma."),
    LEAVE_REQUEST("İzin talebi", "Talep açma, tarih ve bakiye kuralları, listeleme, detay ve geri çekme."),
    APPROVAL("Onay ve red", "Kimin onaylayabileceği (BR-07), onayda bakiye düşümü ve gerekçeli red."),
    CANCELLATION("İzin iptali", "Onaylı iznin iptali, iptal talebi açma, kabul, red ve vazgeçme."),
    HISTORY("İzin geçmişi (denetim kaydı)", "İK'nın şirket genelindeki durum değişikliklerini görmesi."),
    GENERAL("Genel API davranışı", "Bütün hata cevaplarının aynı biçimde dönmesi.");

    private final String label;
    private final String description;

    Category(String label, String description) {
        this.label = label;
        this.description = description;
    }

    public String label() {
        return label;
    }

    public String description() {
        return description;
    }
}
