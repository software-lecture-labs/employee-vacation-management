package com.dogus.vacation.apitest.support;

import java.util.Map;

/**
 * Testlerin oluşturduğu bir çalışan. Şifresi koşuya özel rastgele üretilir ve yalnızca bellekte
 * tutulur; token ilk kullanımda gerçek giriş isteğiyle alınır.
 */
public final class QaUser {

    private final long id;
    private final String email;
    private final String password;
    private final String role;
    private final String displayName;
    private final Long managerId;
    private final long departmentId;
    private String token;

    QaUser(long id, String email, String password, String role, String displayName, Long managerId,
           long departmentId) {
        this.id = id;
        this.email = email;
        this.password = password;
        this.role = role;
        this.displayName = displayName;
        this.managerId = managerId;
        this.departmentId = departmentId;
        Masking.registerSecret(password);
    }

    /** Girişi zaten yapılmış (token'ı alınmış) kullanıcı. */
    static QaUser withToken(long id, String email, String password, String role, String displayName, Long managerId,
                            long departmentId, String token) {
        QaUser user = new QaUser(id, email, password, role, displayName, managerId, departmentId);
        Masking.registerSecret(token);
        user.token = token;
        return user;
    }

    /** Şifre değiştirildiğinde yeni şifreyle giriş yapılabilsin diye kullanıcıyı günceller. */
    public QaUser withPassword(String newPassword) {
        Masking.registerSecret(newPassword);
        return new QaUser(id, email, newPassword, role, displayName, managerId, departmentId);
    }

    /** Token; yoksa {@code POST /api/auth/login} ile (hazırlık adımı olarak) alınır. */
    public synchronized String token() {
        if (token == null) {
            ApiResponse login = ApiRequest.post("/api/auth/login")
                    .json(Map.of("email", email, "password", password))
                    .step("Hazırlık: " + displayName + " giriş yapar")
                    .setup()
                    .expect(200)
                    .send();
            token = login.json().getString("accessToken");
            Masking.registerSecret(token);
        }
        return token;
    }

    public long id() { return id; }
    public String email() { return email; }
    /** Yalnızca istek gövdesinde kullanılır; raporda maskelenir. */
    public String password() { return password; }
    public String role() { return role; }
    public String displayName() { return displayName; }
    public Long managerId() { return managerId; }
    public long departmentId() { return departmentId; }

    @Override
    public String toString() {
        return displayName + " (#" + id + ", " + role + ")";
    }
}
