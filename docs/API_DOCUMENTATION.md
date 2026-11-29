# API Dokümantasyonu

Bu dosya REST API'nin kısa bir haritasıdır: nasıl giriş yapılır, hangi rol hangi adresi
kullanabilir, hatalar nasıl döner ve tipik bir izin akışı hangi isteklerle yürür. Her ucun
alan alan açıklaması ve örnek istek/cevapları **Swagger UI**'dadır; bu dosya onu tekrar etmez.

| | Adres (yerel) |
|---|---|
| Swagger UI | http://localhost:8080/swagger-ui.html |
| OpenAPI (JSON) | http://localhost:8080/v3/api-docs |
| API kökü | http://localhost:8080/api |

> Swagger'daki örnekler `OpenApiDocumentationTest` ile koddaki Response record'larına bağlıdır:
> bir alan adı değişip örnek eskirse build kırılır.

---

## 1. Giriş ve token

Giriş dışındaki bütün uçlar JWT ister.

```bash
curl -s -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email": "ayse.demir@demo.local", "password": "<DEMO_PASSWORD>"}'
```

Cevap: `accessToken`, `tokenType` (`Bearer`), `expiresAt` ve giriş yapan çalışan (`employee`).
Token varsayılan olarak 60 dakika geçerlidir (`JWT_EXPIRATION_MINUTES`). Sonraki isteklerde:

```
Authorization: Bearer <accessToken>
```

**Swagger'da:** sağ üstteki **Authorize** düğmesine yalnızca token'ı yapıştırın (`Bearer` yazmadan).

Demo kullanıcılar ve rolleri README'deki "Demo Veriler" tablosundadır; şifre `.env`'deki
`DEMO_PASSWORD` değeridir.

`GET /api/me` giriş yapan kişinin bilgilerini döner.

---

## 2. Roller

| Rol | Ne yapabilir |
|---|---|
| `EMPLOYEE` | Kendi izin taleplerini açar, listeler, geri çeker; onaylı izni için iptal talebi açar; kendi bakiyesini görür |
| `MANAGER` | Çalışanın yaptıkları + ekibinin taleplerini onaylar/reddeder, ekibinin bakiyesini görür, ekibinin onaylı iznini iptal eder |
| `HR` | Yöneticinin yaptıkları (yöneticisi olmayan çalışanlar ve diğer İK'lar için) + çalışan, departman, izin türü yönetimi, şirket izin geçmişi, yıllık hak ediş ve devir |

Rol kontrolü Controller'da (`@PreAuthorize`) yapılır; yanlış rol **403** alır. "Bu talebe bu
kişi mi karar verir" kontrolü ise Handler'da `ApproverResolver` ile yapılır (BR-07):

- Çalışanın talebine **aktif yöneticisi** karar verir.
- Yöneticisi yoksa veya pasifse **herhangi bir İK** karar verir.
- İK'nın talebine **kendisi dışındaki bir İK** karar verir.
- Kimse kendi talebine karar veremez: `403 SELF_APPROVAL_NOT_ALLOWED` (FR-24).

---

## 3. Uç noktalar

"Rol" sütunu Controller'daki rol kontrolüdür; "herkes" giriş yapmış her rol demektir.

### Kimlik

| Metot | Adres | Rol | Açıklama |
|---|---|---|---|
| POST | `/api/auth/login` | — (açık) | E-posta ve şifreyle token al |
| GET | `/api/me` | herkes | Giriş yapan çalışan |
| PUT | `/api/me/password` | herkes | Kendi şifresini değiştir; 204, mevcut şifre yanlışsa 422 |

### İzin talepleri ve onay (FR-14 – FR-24)

| Metot | Adres | Rol | Açıklama |
|---|---|---|---|
| POST | `/api/leave-requests` | herkes | Talep aç; 201 ve `Location` başlığı |
| GET | `/api/leave-requests/mine` | herkes | Kendi taleplerim; `status`, `page`, `size` |
| GET | `/api/leave-requests/pending` | MANAGER, HR | Karar bekleyen talepler ve iptal talepleri; acil olanlar `urgent: true` |
| GET | `/api/leave-requests/{id}` | herkes* | Talep detayı ve durum geçmişi (*sahibi, yöneticisi, onaylayıcısı, İK) |
| POST | `/api/leave-requests/{id}/withdraw` | herkes* | Bekleyen talebi geri çek (*yalnızca sahibi) |
| POST | `/api/leave-requests/{id}/approve` | MANAGER, HR | Onayla; durum, geçmiş ve bakiye düşümü tek transaction (T1) |
| POST | `/api/leave-requests/{id}/reject` | MANAGER, HR | Gerekçeyle reddet; gövde `{"reason": "..."}` zorunlu |

### İptal (FR-23, FR-25, FR-28, FR-29)

| Metot | Adres | Rol | Açıklama |
|---|---|---|---|
| POST | `/api/leave-requests/{id}/cancel` | MANAGER, HR | Onaylı izni şirket adına iptal et; gün iadesi (T2) |
| POST | `/api/leave-requests/{id}/cancel-request` | herkes* | Onaylı iznim için iptal talebi aç (*yalnızca sahibi) |
| POST | `/api/leave-requests/{id}/cancel-request/approve` | MANAGER, HR | İptal talebini kabul et; gün iadesi (T2) |
| POST | `/api/leave-requests/{id}/cancel-request/reject` | MANAGER, HR | İptal talebini reddet; gövde isteğe bağlı |
| POST | `/api/leave-requests/{id}/cancel-request/withdraw` | herkes* | İptal talebimden vazgeç (*yalnızca sahibi) |

Başlangıç günü gelene kadar karar verilmeyen iptal talepleri her gece 00:05'te sonuçsuz olur (FR-31, T5).

### İzin geçmişi (FR-26)

| Metot | Adres | Rol | Açıklama |
|---|---|---|---|
| GET | `/api/leave-requests/history` | HR | Şirket izin geçmişi; `from`, `to`, `departmentId`, `status`, `employeeId`, `page`, `size` |

### Bakiye (FR-32 – FR-35)

| Metot | Adres | Rol | Açıklama |
|---|---|---|---|
| GET | `/api/leave-balances/mine` | herkes | Kendi bakiyelerim; `year` |
| GET | `/api/employees/{id}/leave-balances` | MANAGER, HR | Bir çalışanın bakiyeleri (yönetici yalnızca ekibini); `year` |
| POST | `/api/leave-balances/accruals` | HR | Yıllık hak ediş (T3); `year` |
| POST | `/api/leave-balances/carry-overs` | HR | Kullanılmayan yıllık izni devret; `fromYear` |

### İzin türleri

| Metot | Adres | Rol | Açıklama |
|---|---|---|---|
| GET | `/api/leave-types` | herkes | İzin türleri |
| POST | `/api/leave-types` | HR | Tür ekle; 201 |
| PUT | `/api/leave-types/{id}` | HR | Ad, yıllık sınır, aktiflik |

### Organizasyon

| Metot | Adres | Rol | Açıklama |
|---|---|---|---|
| GET | `/api/departments` | herkes | Departmanlar; `page`, `size` |
| POST | `/api/departments` | HR | Departman ekle; 201 |
| PUT | `/api/departments/{id}` | HR | Departmanı güncelle |
| GET | `/api/employees` | HR | Çalışanlar; `departmentId`, `active`, `page`, `size` |
| POST | `/api/employees` | HR | Çalışan ekle; ilk şifre ve bakiyeler aynı transaction'da (T4); 201 |
| GET | `/api/employees/{id}` | HR | Çalışan detayı |
| PUT | `/api/employees/{id}` | HR | Çalışanı güncelle |
| POST | `/api/employees/{id}/deactivate` | HR | Çalışanı pasifleştir |

---

## 4. Sayfalama

Liste dönen uçlar `page` (0'dan başlar) ve `size` alır. Verilmezse `page=0`, `size=20`;
`size` en fazla 100'dür, fazlası **400** (NFR-07). Cevaptaki sayfa nesnesi:

```json
{"content": [ ... ], "page": 0, "size": 20, "totalElements": 2, "totalPages": 1}
```

---

## 5. Hatalar

Bütün hatalar aynı biçimde döner; stack trace gösterilmez (NFR-05, `GlobalExceptionHandler`):

```json
{
  "timestamp": "2026-11-29T10:15:30+03:00",
  "status": 409,
  "code": "OVERLAPPING_LEAVE_REQUEST",
  "message": "Bu tarihlerle çakışan bir izin talebiniz var.",
  "path": "/api/leave-requests",
  "fieldErrors": []
}
```

`fieldErrors` yalnızca 400'de doludur: `[{"field": "endDate", "message": "..."}]`.

| HTTP | Ne zaman | Örnek `code` |
|---|---|---|
| 400 | İstek alanları geçersiz (Bean Validation veya `XxxValidator`) | `VALIDATION_FAILED` |
| 401 | Token yok, geçersiz veya süresi dolmuş; giriş bilgileri yanlış | `AUTHENTICATION_REQUIRED`, `INVALID_CREDENTIALS` |
| 403 | Rol veya bu kayıt için yetki yok | `ACTION_NOT_ALLOWED`, `SELF_APPROVAL_NOT_ALLOWED` |
| 404 | Kayıt yok | `LEAVE_REQUEST_NOT_FOUND`, `EMPLOYEE_NOT_FOUND`, `LEAVE_TYPE_NOT_FOUND` |
| 409 | Durum buna izin vermiyor, çakışma, aynı anda değişiklik | `INVALID_STATUS_TRANSITION`, `OVERLAPPING_LEAVE_REQUEST`, `CONCURRENT_UPDATE`, `DUPLICATE_VALUE` |
| 422 | İş kuralı ihlali | `INSUFFICIENT_BALANCE`, `EXCUSE_LEAVE_LIMIT_EXCEEDED`, `LEAVE_TYPE_INACTIVE`, `INACTIVE_EMPLOYEE`, `WRONG_CURRENT_PASSWORD` |

Kodların tam listesi: `domain/exception/ErrorCode.java`.

---

## 6. Talebin durumları

```
            ┌──────── withdraw ────────► WITHDRAWN
            │
PENDING ────┼──────── reject ──────────► REJECTED
            │
            └──────── approve ─────────► APPROVED ──── cancel ───────────────────► CANCELLED
                                            │                                        ▲
                                      cancel-request                                 │
                                            ▼                                        │
                                     CANCEL_REQUESTED ── cancel-request/approve ─────┘
                                       │         │
                       cancel-request/reject   gece görevi (başlangıç günü)
                       cancel-request/withdraw   │
                                       ▼         ▼
                                   APPROVED   CANCEL_REQUEST_EXPIRED
```

Bakiye yalnızca iki noktada değişir: **APPROVED**'a geçişte düşülür (T1), **CANCELLED**'a geçişte
iade edilir (T2). Her geçiş aynı transaction'da `leave_request_history` tablosuna yazılır.

---

## 7. Örnek akış: talep aç → onayla

Demo verisiyle (Ayşe'nin yöneticisi Ahmet):

```bash
API=http://localhost:8080/api
login() { curl -s -X POST $API/auth/login -H "Content-Type: application/json" \
  -d "{\"email\": \"$1\", \"password\": \"$DEMO_PASSWORD\"}" | jq -r .accessToken; }

AYSE=$(login ayse.demir@demo.local)
AHMET=$(login ahmet.yilmaz@demo.local)

# 1. Ayşe yıllık izin talebi açar (leaveTypeId: GET /api/leave-types)
curl -s -X POST $API/leave-requests -H "Authorization: Bearer $AYSE" \
  -H "Content-Type: application/json" \
  -d '{"leaveTypeId": 1, "startDate": "2026-12-14", "endDate": "2026-12-16", "reason": "Aile ziyareti"}'

# 2. Ahmet onay bekleyenlere bakar
curl -s $API/leave-requests/pending -H "Authorization: Bearer $AHMET"

# 3. Ahmet onaylar (id: 1. adımın cevabındaki leave.id)
curl -s -X POST $API/leave-requests/42/approve -H "Authorization: Bearer $AHMET"

# 4. Ayşe'nin bakiyesi 3 gün düşmüştür
curl -s $API/leave-balances/mine -H "Authorization: Bearer $AYSE"
```

Reddetmek için 3. adım yerine:

```bash
curl -s -X POST $API/leave-requests/42/reject -H "Authorization: Bearer $AHMET" \
  -H "Content-Type: application/json" -d '{"reason": "Ekip o hafta yoğun"}'
```
