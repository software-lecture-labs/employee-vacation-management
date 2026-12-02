# API Test Analizi — Çalışan İzin Yönetim Sistemi

> **Aşama:** 1 — Proje tanıma ve analiz (test çalıştırılmadı, kod değiştirilmedi, API'ye istek gönderilmedi)
> **Tarih:** 01.12.2026 · **Dal:** `test/balance-endpoints-in-swagger` · **Son commit:** `2a26e04`
> **Kaynak:** `src/main`, `src/test`, `db/scripts`, `docs/*.md`, `README.md`. `.env` dosyası (gizli değerler) okunmadı.

İşaretler: ✔ kodda doğrulandı · ⚠ risk / çelişki · ❓ bilgi eksik, onayınız gerekiyor

---

## İçindekiler

1. [Mimari özeti](#1-mimari-özeti)
2. [Endpoint envanteri](#2-endpoint-envanteri)
3. [Endpoint bazında Request ve Response yapıları](#3-endpoint-bazında-request-ve-response-yapıları)
4. [Kimlik doğrulama, roller ve yetkiler](#4-kimlik-doğrulama-roller-ve-yetkiler)
5. [Hata modeli ve HTTP kod eşlemesi](#5-hata-modeli-ve-http-kod-eşlemesi)
6. [İş kuralları](#6-iş-kuralları)
7. [Validasyon kuralları](#7-validasyon-kuralları)
8. [Veritabanı yapısı ve ilişkiler](#8-veritabanı-yapısı-ve-ilişkiler)
9. [Test edilebilir senaryolar](#9-test-edilebilir-senaryolar)
10. [Swagger ile kaynak kod karşılaştırması](#10-swagger-ile-kaynak-kod-karşılaştırması)
11. [Eksik veya çelişkili API tanımları ve riskler](#11-eksik-veya-çelişkili-api-tanımları-ve-riskler)
12. [Mevcut test altyapısı](#12-mevcut-test-altyapısı)
13. [Test ortamı için gerekli hazırlıklar](#13-test-ortamı-için-gerekli-hazırlıklar)
14. [Açık sorular](#14-açık-sorular)

---

## 1. Mimari özeti

| Konu | Değer |
|---|---|
| Çatı | Spring Boot **4.1.2**, Java **21**, Maven (`mvnw`) |
| Web | `spring-boot-starter-webmvc`, springdoc-openapi (Swagger UI `/swagger-ui.html`, JSON `/v3/api-docs`) |
| Güvenlik | `spring-boot-starter-security-oauth2-resource-server`, JWT **HS256**, stateless, CSRF kapalı |
| Kalıcılık | Spring Data JPA, PostgreSQL 17, şema `leave_mgmt`, `ddl-auto: validate` (şema SQL scriptleriyle kurulur) |
| Saat dilimi | `Europe/Istanbul` (`Clock` bean'i; tarih kuralları buradan okunur) |
| Port | `8080` |
| Paketleme | WAR uyumlu (`spring-boot-starter-tomcat` *provided*, `webapp/WEB-INF/glassfish-web.xml` → Payara) |

**Katmanlar** (`com.dogus.vacation`):

```
api/            → Controller'lar (iş kuralı yok), advice/GlobalExceptionHandler, docs/*Api (Swagger arayüzleri)
application/    → mediator (SpringMediator), usecase/<modül>/<işlem>/{Request,Response,Handler,Validator}
domain/         → model (entity), policy (ApproverResolver, EntitlementPolicy, WorkingDayCalculator…),
                  service (LeaveBalanceService, LeaveHistoryService), exception (ErrorCode, ErrorCategory)
infrastructure/ → persistence (repository + specification), security (JWT), config, scheduler, seed
```

**İstek akışı:** `Controller → Mediator.send(request)` → (1) Jakarta anotasyon doğrulaması → (2) anotasyonlar geçerse `XxxValidator` (alanlar arası kurallar) → hata varsa `ValidationException` (400, Handler hiç çağrılmaz) → (3) `XxxHandler` (`@Transactional`; veritabanına bakan kurallar, yetki, durum geçişi).

> Not: Controller'larda `@Valid` **yoktur**; doğrulama mediator'dadır. Bu nedenle anotasyon hataları ile Validator hataları aynı anda dönmez — önce anotasyon hataları, onlar temizse Validator hataları gelir. Test beklentileri buna göre yazılmalıdır.

32 use case vardır: 31'i REST endpoint, 1'i gece görevi (`ExpireCancellationRequests`, endpoint'i yok).

---

## 2. Endpoint envanteri

Toplam **31 REST endpoint** + 4 açık yardımcı adres. "Rol" sütunu `@PreAuthorize` kontrolüdür; "Herkes" = geçerli token'lı her rol. "Kayda bağlı yetki" Handler'daki ikinci katmandır.

| # | Metot | Adres | Rol | Kayda bağlı yetki (Handler) | Başarı | Use case |
|---|---|---|---|---|---|---|
| 1 | POST | `/api/auth/login` | Açık | — | 200 | Login |
| 2 | GET | `/api/me` | Herkes | — | 200 | GetMyProfile |
| 3 | PUT | `/api/me/password` | Herkes | Aktif olmalı | **204** | ChangeMyPassword |
| 4 | GET | `/api/departments` | Herkes | — | 200 | ListDepartments |
| 5 | POST | `/api/departments` | HR | — | **201** + `Location` | CreateDepartment |
| 6 | PUT | `/api/departments/{id}` | HR | — | 200 | UpdateDepartment |
| 7 | GET | `/api/employees` | HR | — | 200 | ListEmployees |
| 8 | POST | `/api/employees` | HR | — | **201** + `Location` | CreateEmployee (T4) |
| 9 | GET | `/api/employees/{id}` | HR | — | 200 | GetEmployee |
| 10 | PUT | `/api/employees/{id}` | HR | BR-13, döngü | 200 | UpdateEmployee |
| 11 | POST | `/api/employees/{id}/deactivate` | HR | BR-13 | 200 | DeactivateEmployee |
| 12 | GET | `/api/employees/{id}/leave-balances` | MANAGER, HR | Yönetici yalnızca doğrudan ekibi | 200 | GetEmployeeBalances |
| 13 | GET | `/api/leave-balances/mine` | Herkes | Token sahibi | 200 | GetMyBalances |
| 14 | POST | `/api/leave-balances/accruals?year=` | HR | Aktif İK | **201** | RunAnnualAccrual (T3) |
| 15 | POST | `/api/leave-balances/carry-overs?fromYear=` | HR | Aktif İK | 200 | RunCarryOver |
| 16 | GET | `/api/leave-types` | Herkes | — | 200 | ListLeaveTypes |
| 17 | POST | `/api/leave-types` | HR | — | **201** + `Location` | CreateLeaveType |
| 18 | PUT | `/api/leave-types/{id}` | HR | — | 200 | UpdateLeaveType |
| 19 | POST | `/api/leave-requests` | Herkes | Aktif çalışan; sahibi token'dan | **201** + `Location` | SubmitLeave |
| 20 | GET | `/api/leave-requests/mine` | Herkes | Token sahibi | 200 | GetMyLeaves |
| 21 | GET | `/api/leave-requests/pending` | MANAGER, HR | Sorguda BR-07 | 200 | GetPendingApprovals |
| 22 | GET | `/api/leave-requests/{id}` | Herkes | Sahibi, yöneticisi, onaylayıcısı, İK | 200 | GetLeaveDetail |
| 23 | POST | `/api/leave-requests/{id}/withdraw` | Herkes | Yalnızca sahibi | 200 | WithdrawLeave |
| 24 | POST | `/api/leave-requests/{id}/approve` | MANAGER, HR | Onaylayıcı (BR-07), kendi talebi değil | 200 | ApproveLeave (T1) |
| 25 | POST | `/api/leave-requests/{id}/reject` | MANAGER, HR | Onaylayıcı (BR-07), kendi talebi değil | 200 | RejectLeave |
| 26 | POST | `/api/leave-requests/{id}/cancel` | MANAGER, HR | Onaylayıcı (BR-15) | 200 | CancelLeave (T2) |
| 27 | POST | `/api/leave-requests/{id}/cancel-request` | Herkes | Yalnızca sahibi | 200 | RequestLeaveCancellation |
| 28 | POST | `/api/leave-requests/{id}/cancel-request/approve` | MANAGER, HR | Onaylayıcı | 200 | ApproveLeaveCancellation (T2) |
| 29 | POST | `/api/leave-requests/{id}/cancel-request/reject` | MANAGER, HR | Onaylayıcı | 200 | RejectLeaveCancellation |
| 30 | POST | `/api/leave-requests/{id}/cancel-request/withdraw` | Herkes | Yalnızca sahibi | 200 | WithdrawLeaveCancellation |
| 31 | GET | `/api/leave-requests/history` | HR | — | 200 | SearchLeaveHistory |

**Token istemeyen adresler** (`SecurityConfig.PUBLIC_PATHS`): `POST /api/auth/login`, `/swagger-ui.html`, `/swagger-ui/**`, `/v3/api-docs/**`, `/actuator/health`, `/error`.

**Endpoint'i olmayan işlem:** `CancellationExpiryJob` — her gece 00:05 (Europe/Istanbul), cron `app.scheduling.cancellation-expiry-cron`, kapatma `app.scheduling.enabled=false`.

**Uygulanmamış (bonus) endpoint'ler** — `REQUIREMENTS.md`'de geçer, kodda yok: `GET /api/reports/team-calendar` (FR-36), `GET /api/reports/department-usage` (FR-37), `GET|POST /api/public-holidays` (FR-38). Bunlar **404** döner; test kapsamı dışında tutulmalı.

---

## 3. Endpoint bazında Request ve Response yapıları

### 3.1 Ortak yapılar (View record'ları)

| View | Alanlar |
|---|---|
| `EmployeeView` | `id`, `firstName`, `lastName`, `email`, `role` (EMPLOYEE/MANAGER/HR), `active`, `hireDate`, `birthDate`, `departmentId`, `departmentName`, `manager` (`EmployeeRef` \| null) — şifre/hash/version **dönmez** |
| `EmployeeRef` | `id`, `fullName` |
| `DepartmentView` | `id`, `name` |
| `LeaveTypeView` | `id`, `code`, `name`, `deductsFromBalance`, `annualLimitDays` (BigDecimal \| null), `active` |
| `LeaveTypeRef` | `id`, `code`, `name` |
| `BalanceView` | `leaveType` (`LeaveTypeRef`), `year`, `entitledDays`, `usedDays`, `remainingDays` |
| `LeaveRequestView` (liste) | `id`, `employee`, `leaveType`, `startDate`, `endDate`, `workingDays`, `status` |
| `LeaveRequestDetailView` | `LeaveRequestView` alanları + `reason`, `approver`, `decisionNote`, `decidedAt`, `cancelRequestReason`, `cancelRequestedAt`, `cancelledBy`, `cancelReason`, `cancelledAt` |
| `HistoryEntryView` | `id`, `occurredAt`, `leaveRequestId`, `employee`, `departmentName`, `leaveType`, `startDate`, `endDate`, `fromStatus` (açılışta null), `toStatus`, `actor` (gece görevinde null), `note` |
| `PendingApprovalView` | `kind` (`LEAVE_REQUEST` \| `CANCELLATION_REQUEST`), `leave` (`LeaveRequestView`), `cancelRequestReason`, `urgent` |
| `PageResponse<T>` | `content[]`, `page`, `size`, `totalElements`, `totalPages` |

Tarihler `yyyy-MM-dd`; zaman damgaları `OffsetDateTime` (+03:00). Sayılar `BigDecimal` (ör. `3.0` veya `3`; JSON gösterimi testte kontrol edilmeli ❓).

### 3.2 Endpoint bazında

| # | Request (gövde / parametre) | Response gövdesi (üst seviye) |
|---|---|---|
| 1 login | `{ email, password }` | `{ accessToken, tokenType:"Bearer", expiresAt, employee: EmployeeView }` |
| 2 me | — | `{ employee: EmployeeView }` |
| 3 me/password | `{ currentPassword, newPassword }` | **gövde yok** (204) |
| 4 departments GET | `?page&size` | `{ departments: PageResponse<DepartmentView> }` — ada göre, sonra id |
| 5 departments POST | `{ name }` | `{ department: DepartmentView }` |
| 6 departments PUT | `{ name }` (gövdedeki `id` yok sayılır, yoldaki geçerli) | `{ department }` |
| 7 employees GET | `?departmentId&active&page&size` | `{ employees: PageResponse<EmployeeView> }` — soyad, ad, id |
| 8 employees POST | `{ firstName, lastName, email, password, hireDate, birthDate, role, departmentId, managerId? }` | `{ employee: EmployeeView, balances: BalanceView[] }` |
| 9 employees/{id} GET | — | `{ employee }` |
| 10 employees/{id} PUT | `{ firstName, lastName, email, hireDate, birthDate, role, departmentId, managerId? }` (şifre ve aktiflik yok) | `{ employee }` |
| 11 deactivate | — | `{ employee }` (`active:false`) |
| 12 employees/{id}/leave-balances | `?year` | `{ employee: EmployeeRef, year, balances: BalanceView[] }` |
| 13 leave-balances/mine | `?year` | `{ year, balances: BalanceView[] }` |
| 14 accruals | `?year` (zorunlu) | `{ year, accruedEmployees, skippedEmployees, openedBalances, runAt }` |
| 15 carry-overs | `?fromYear` (zorunlu) | `{ fromYear, toYear, carriedEmployees, carriedDays, skippedEmployees, runAt }` |
| 16 leave-types GET | — | `{ leaveTypes: LeaveTypeView[] }` — sayfasız, id sırası, pasifler dahil |
| 17 leave-types POST | `{ code, name, deductsFromBalance, annualLimitDays? }` | `{ leaveType: LeaveTypeView }` (aktif oluşur) |
| 18 leave-types PUT | `{ name, annualLimitDays?, active }` (kod ve `deductsFromBalance` değişmez) | `{ leaveType }` |
| 19 leave-requests POST | `{ leaveTypeId, startDate, endDate, reason? }` | `{ leave: LeaveRequestDetailView }` (status `PENDING`) |
| 20 mine | `?status&page&size` | `{ leaves: PageResponse<LeaveRequestView> }` — startDate desc, id desc |
| 21 pending | `?page&size` | `{ items: PageResponse<PendingApprovalView> }` — startDate asc, id asc |
| 22 {id} GET | — | `{ leave: LeaveRequestDetailView, history: HistoryEntryView[] }` (eskiden yeniye) |
| 23 withdraw | — | `{ leave }` (`WITHDRAWN`) |
| 24 approve | — | `{ leave }` (`APPROVED`) |
| 25 reject | `{ reason }` (gövde **zorunlu**) | `{ leave }` (`REJECTED`) |
| 26 cancel | `{ reason }` | `{ leaveRequest }` ⚠ alan adı `leaveRequest` |
| 27 cancel-request | `{ reason }` | `{ leaveRequest }` |
| 28 cancel-request/approve | — | `{ leaveRequest }` |
| 29 cancel-request/reject | `{ reason? }` (gövde isteğe bağlı) | `{ leaveRequest }` |
| 30 cancel-request/withdraw | — | `{ leaveRequest }` |
| 31 history | `?from&to&departmentId&status&employeeId&page&size` | `{ history: PageResponse<HistoryEntryView> }` — occurredAt desc |

> ⚠ Talep modülü cevapları `leave`, iptal modülü cevapları `leaveRequest` alanıyla sarılır (aynı `LeaveRequestDetailView`). Bilinçli olabilir ama istemci için tutarsızdır; testler bu adları ayrı ayrı doğrulamalı.

---

## 4. Kimlik doğrulama, roller ve yetkiler

### 4.1 Kimlik doğrulama ✔

- `POST /api/auth/login` → BCrypt karşılaştırması → JWT (HS256). Claim'ler: `iss=employee-vacation-management`, `sub=<çalışan id>`, `role`, `email`, `iat`, `exp`.
- Süre: `JWT_EXPIRATION_MINUTES` (varsayılan **60 dk**). Refresh token **yok**; şifre değişince eski token'lar süreleri dolana kadar geçerli (plan K-8).
- Kayıtlı olmayan e-posta, yanlış şifre ve **pasif çalışan** aynı cevabı alır: **401 `INVALID_CREDENTIALS`** (kullanıcı keşfi engellenir; bilinmeyen e-postada da sahte BCrypt karşılaştırması yapılır).
- Token yok / bozuk / süresi dolmuş / başka algoritma → **401 `AUTHENTICATION_REQUIRED`** + `WWW-Authenticate: Bearer` başlığı (`RestAuthenticationEntryPoint`).
- E-posta karşılaştırması büyük/küçük harf duyarsızdır (`findByEmailIgnoreCase`, DB'de `lower(email)` tekil indeksi).

### 4.2 Yetkilendirme (iki katman) ✔

1. **Rol katmanı** — `@PreAuthorize`; JWT'deki `role` → `ROLE_<ROL>`. Yetersiz rol → **403 `ACTION_NOT_ALLOWED`** (`RestAccessDeniedHandler`).
2. **Kayda bağlı katman** — Handler'da:
   - `ApproverResolver.checkCanDecide` (onay, red, şirket adına iptal, iptal talebi kabul/red): kendi talebi → **403 `SELF_APPROVAL_NOT_ALLOWED`**, onaylayıcı değil → **403 `ACTION_NOT_ALLOWED`**.
   - Sahiplik (`withdraw`, `cancel-request`, `cancel-request/withdraw`): sahibi değilse **403 `ACTION_NOT_ALLOWED`** (yönetici/İK dahil).
   - Talep detayı: sahibi, sahibin yöneticisi, karar verebilecek kişi veya İK; aksi halde 403.
   - Çalışan bakiyesi: İK herkesi, MANAGER yalnızca `manager_id` = kendisi olanları; aksi halde 403.

### 4.3 Rol × yetki matrisi

| İşlem | EMPLOYEE | MANAGER | HR |
|---|---|---|---|
| Giriş, profil, şifre değiştirme | ✔ | ✔ | ✔ |
| Kendi talebi: aç, listele, detay, geri çek, iptal talebi aç/vazgeç | ✔ | ✔ | ✔ |
| Kendi bakiyesi | ✔ | ✔ | ✔ |
| İzin türü ve departman **listeleme** | ✔ | ✔ | ✔ |
| Onay bekleyenler | 403 | Ekibi (yöneticisi olduğu, İK olmayan çalışanlar) | Yöneticisiz / yöneticisi pasif çalışanlar + diğer İK'lar |
| Onay / red / şirket adına iptal / iptal talebine karar | 403 | Yalnızca aktif yöneticisi olduğu ekip | Yöneticisiz veya yöneticisi pasif olanlar; diğer İK'lar (kendisi hariç) |
| Başkasının bakiyesi | 403 | Doğrudan bağlı ekip | Herkes |
| Talep detayı (başkasının) | Yöneticisiyse ✔, değilse 403 | Ekip / karar verebildikleri | Herkes |
| Çalışan CRUD, departman/izin türü ekle-güncelle, hak ediş, devir, şirket geçmişi | 403 | 403 | ✔ |

### 4.4 Onaylayıcı kuralı (BR-07 / BR-15) ✔

`ApproverResolver.resolve(talepSahibi)`:
1. Talep sahibi **HR** → kendisi dışındaki herhangi bir **aktif HR** (yöneticisi olsa bile).
2. Değilse ve **aktif yöneticisi** varsa → yalnızca o yönetici (İK karar veremez).
3. Yöneticisi yok veya pasif → herhangi bir aktif HR.

Kural her işlem anında yeniden hesaplanır (talep beklerken yönetici değişirse yeni yönetici karar verir). Karar veren kişinin **aktif** olması şarttır.

---

## 5. Hata modeli ve HTTP kod eşlemesi

Tek biçim (`ErrorResponse`, NFR-05):

```json
{ "timestamp": "2026-12-01T10:15:30+03:00", "status": 409, "code": "OVERLAPPING_LEAVE_REQUEST",
  "message": "Bu tarihlerle çakışan bir izin talebiniz var.", "path": "/api/leave-requests", "fieldErrors": [] }
```

| HTTP | Kaynak | `code` değerleri |
|---|---|---|
| 400 | Mediator doğrulaması | `VALIDATION_FAILED` + `fieldErrors[{field, message}]` (alan adına göre sıralı) |
| 400 | Spring MVC (bozuk JSON, eksik gövde, tip uyuşmazlığı: `?year=abc`, `?status=FOO`, `?from=01-12-2026`, `/{id}` = `abc`) | `BAD_REQUEST`, `fieldErrors: []` ⚠ |
| 401 | Giriş | `INVALID_CREDENTIALS` |
| 401 | Security filtresi | `AUTHENTICATION_REQUIRED` |
| 403 | Rol / kayıt | `ACTION_NOT_ALLOWED`, `SELF_APPROVAL_NOT_ALLOWED` |
| 404 | İş kuralı | `EMPLOYEE_NOT_FOUND`, `DEPARTMENT_NOT_FOUND`, `LEAVE_TYPE_NOT_FOUND`, `LEAVE_REQUEST_NOT_FOUND`, `LEAVE_BALANCE_NOT_FOUND` |
| 404 | Spring MVC (olmayan adres) | `NOT_FOUND` |
| 405 / 406 / 415 | Spring MVC | `METHOD_NOT_ALLOWED` / `NOT_ACCEPTABLE` / `UNSUPPORTED_MEDIA_TYPE` |
| 409 | Durum / çakışma | `INVALID_STATUS_TRANSITION`, `OVERLAPPING_LEAVE_REQUEST`, `DUPLICATE_VALUE`, `CONCURRENT_UPDATE`, `ACCRUAL_ALREADY_RUN`, `ACCRUAL_NOT_RUN` |
| 422 | İş kuralı | `INSUFFICIENT_BALANCE`, `EXCUSE_LEAVE_LIMIT_EXCEEDED`, `MINIMUM_ACTIVE_HR_REQUIRED`, `MANAGER_CYCLE`, `INACTIVE_EMPLOYEE`, `WRONG_CURRENT_PASSWORD`, `LEAVE_TYPE_INACTIVE` |
| 500 | Beklenmeyen | `INTERNAL_ERROR`, mesaj "Beklenmeyen bir hata oluştu." (stack trace yok) |

> ⚠ Tip uyuşmazlığı ve eksik gövde hataları `VALIDATION_FAILED` değil `BAD_REQUEST` kodu ve boş `fieldErrors` ile döner. Swagger "400 doğrulama" diyor; testlerde iki biçim ayrı beklenmeli.

---

## 6. İş kuralları

Kaynak: `docs/REQUIREMENTS.md` + kod. "Kod" sütunu kuralın uygulandığı yerdir. Analiz dokümanının kendisi repoda yok (❓ bkz. §14).

| Kod | Kural | Uygulandığı yer | HTTP etkisi |
|---|---|---|---|
| BR-01 | İzin gününe başlangıç ve bitiş dahil; yalnızca Pzt–Cum sayılır (resmi tatil yok) | `WeekdayWorkingDayCalculator` | `workingDays` |
| BR-02 | Resmi tatiller düşülür (bonus) | **Uygulanmadı** | — |
| BR-03 | ANNUAL ve EXCUSE bakiyeden düşer; SICK ve UNPAID düşmez | `LeaveBalanceService` | Bakiye kontrolü atlanır |
| BR-04 | Mazeret izni yılda en fazla 5 gün (PENDING, APPROVED, CANCEL_REQUESTED, CANCEL_REQUEST_EXPIRED talepler sayılır) | `SubmitLeaveHandler.checkAnnualLimit` (yıllık sınırı olan her tür için) | 422 `EXCUSE_LEAVE_LIMIT_EXCEEDED` |
| BR-05 | Bakiye negatife düşmez; talepte **ve** onayda kontrol | `SubmitLeaveHandler`, `LeaveBalance.use`, DB `CHECK used_days <= entitled_days` | 422 `INSUFFICIENT_BALANCE` |
| BR-06 | Geçmiş tarihe talep yok; bitiş ≥ başlangıç; aynı takvim yılı; 1–30 iş günü | `SubmitLeaveValidator`, `SubmitLeaveHandler` | 400 |
| BR-07 | Onaylayıcı sırası (§4.4) | `ApproverResolver` | 403 |
| BR-08 | Onaylı izin yalnızca **başlangıç gününden önce** iptal edilir / iptal talebi açılır / iptal talebi kabul edilir (`today < startDate`) | `LeaveRequest` | 409 `INVALID_STATUS_TRANSITION` |
| BR-09 | Red ve iptalde gerekçe zorunlu (iptal talebinin **reddinde** isteğe bağlı) | Validator'lar + `@NotBlank` | 400 |
| BR-10 | Pasif çalışan giriş yapamaz, talep açamaz, şifre değiştiremez, hak ediş/devir çalıştıramaz | `LoginHandler`, `SubmitLeaveHandler`, `ChangeMyPasswordHandler`, accrual/carry-over | 401 / 422 `INACTIVE_EMPLOYEE` |
| BR-11 | Yıllık hak ediş aynı yıl iki kez çalışmaz | `annual_accrual_runs` + tekil kısıt | 409 `ACCRUAL_ALREADY_RUN` |
| BR-12 | Kullanılmayan yıllık izin sonraki yıla devreder (yalnızca ANNUAL; üst sınır yok) | `RunCarryOverHandler` | 409 `ACCRUAL_NOT_RUN` |
| BR-13 | En az 2 aktif İK (3 aktif İK varken biri pasife alınabilir/rolü değişebilir; 2 varken alınamaz) | `HrMinimumRule` | 422 `MINIMUM_ACTIVE_HR_REQUIRED` |
| BR-14 | Yalnızca sahibi, yalnızca PENDING talebini geri çeker | `WithdrawLeaveHandler`, `LeaveRequest.withdraw` | 403 / 409 |
| BR-15 | Şirket adına iptal yetkisi = onay yetkisi | `ApproverResolver` | 403 |
| BR-16 | Her durum değişikliği aynı transaction'da geçmişe yazılır | `LeaveHistoryService` (MANDATORY) | — |
| BR-17 | İptal talebine onaylayıcı karar verir; günler **yalnızca kabulde** iade edilir | Cancellation handler'ları | — |
| BR-18 | Başlangıca ≤ 3 gün kalan iptal talebi `urgent=true`; başlangıç günü gelince gece görevi `CANCEL_REQUEST_EXPIRED` yapar | `CancellationUrgencyPolicy`, gece görevi | — |

**Koddaki ek kurallar (REQUIREMENTS.md'de BR kodu olmayan):**

| Kural | Yer | HTTP |
|---|---|---|
| Bitiş tarihi geçmiş PENDING talep onaylanamaz, yalnızca reddedilebilir (plan K-11) | `LeaveRequest.approve` | 409 |
| Çakışma kontrolü: PENDING, APPROVED, CANCEL_REQUESTED, CANCEL_REQUEST_EXPIRED talepler; WITHDRAWN/REJECTED/CANCELLED engellemez | `SubmitLeaveHandler` | 409 `OVERLAPPING_LEAVE_REQUEST` |
| Pasif izin türüyle talep açılamaz | `SubmitLeaveHandler` | 422 `LEAVE_TYPE_INACTIVE` |
| Bakiye yılı = talebin **başlangıç yılı**; o yıl bakiye yoksa (ANNUAL/EXCUSE) | `LeaveBalanceService.findBalance` | **404 `LEAVE_BALANCE_NOT_FOUND`** |
| Yeni şifre mevcut şifreyle aynı olamaz | `ChangeMyPasswordValidator` | 400 |
| Mevcut şifre yanlış | `ChangeMyPasswordHandler` | 422 `WRONG_CURRENT_PASSWORD` |
| Yönetici döngüsü yasak; çalışan kendi yöneticisi olamaz | `UpdateEmployeeHandler` / Validator | 422 `MANAGER_CYCLE` / 400 |
| E-posta, departman adı (harf duyarsız), izin türü kodu ve adı (harf duyarlı) tekil | Handler'lar | 409 `DUPLICATE_VALUE` |
| Pasife alma idempotent (zaten pasif → 200, değişiklik yok) | `DeactivateEmployeeHandler` | 200 |
| Hak ediş yalnızca bu yıl veya gelecek yıl için | `RunAnnualAccrualValidator` | 400 |
| Devir yalnızca geçen yıldan bu yıla ve bu yılın hak edişi çalıştıktan sonra; ikinci çalıştırma değişiklik yapmaz | `RunCarryOverValidator` / Handler | 400 / 409 / 200 |
| Yıllık hak (FR-33): kıdem 0 → 0; 1–5 → 14; 6–14 → 20; ≥15 → 26; yaş ≤18 veya ≥50 ise en az 20 (kıdem ≥1 ise). Kıdem ve yaş yalnızca **yıl farkıyla** hesaplanır | `SeniorityAndAgeEntitlementPolicy` | `balances` |
| Yeni çalışana (T4) bu yılın ANNUAL + EXCUSE (5) bakiyesi açılır; işe giriş gelecek yıldaysa bakiye açılmaz | `CreateEmployeeHandler` | 201 `balances` |

### 6.1 Durum makinesi ✔

```
PENDING ──approve──► APPROVED ──cancel-request──► CANCEL_REQUESTED
   │ reject ► REJECTED    │ cancel ► CANCELLED        │ cancel-request/approve ► CANCELLED
   │ withdraw ► WITHDRAWN │                           │ cancel-request/reject | withdraw ► APPROVED
                                                      │ cancel ► CANCELLED
                                                      │ gece görevi (today ≥ startDate) ► CANCEL_REQUEST_EXPIRED
```

Son durumlar: REJECTED, WITHDRAWN, CANCELLED, CANCEL_REQUEST_EXPIRED. Geçersiz geçiş → 409 `INVALID_STATUS_TRANSITION`. Bakiye yalnızca APPROVED'a geçişte düşer (T1), CANCELLED'a geçişte iade edilir (T2).

---

## 7. Validasyon kuralları

Tek alanlık kurallar Request record'larındaki Jakarta anotasyonlarıdır; alanlar arası kurallar Validator'dadır (anotasyonlar geçtikten sonra çalışır).

| Request | Alan | Kural | Mesaj (kısaltılmış) |
|---|---|---|---|
| Login | email | `@NotBlank`, `@Email`, `@Size(max=120)` | E-posta zorunlu / geçerli e-posta |
| | password | `@NotBlank`, `@Size(max=72)` | |
| ChangeMyPassword | currentPassword | `@NotBlank`, `@Size(max=72)` | |
| | newPassword | `@NotBlank`, `@Size(8..72)`; ≠ currentPassword (Validator) | |
| CreateDepartment / UpdateDepartment | name | `@NotBlank`, `@Size(max=100)`; baş/son boşluk kırpılır | |
| Path `{id}` (tüm `{id}`'li işlemler) | id | `@NotNull`, `@Positive` | `id=0` veya negatif → 400 `VALIDATION_FAILED` |
| ListDepartments / ListEmployees / GetMyLeaves / GetPendingApprovals / SearchLeaveHistory | page | `@Min(0)`, boşsa 0 | |
| | size | `@Min(1)`, `@Max(100)`, boşsa 20 | |
| ListEmployees | departmentId | `@Positive` (olmayan departman → boş sayfa, hata değil) | |
| CreateEmployee | firstName, lastName | `@NotBlank`, `@Size(max=50)` | |
| | email | `@NotBlank`, `@Email`, `@Size(max=120)` | |
| | password | `@NotBlank`, `@Size(8..72)` | |
| | hireDate, birthDate, role | `@NotNull` | |
| | departmentId | `@NotNull`, `@Positive` | |
| | managerId | `@Positive` (isteğe bağlı) | |
| | (Validator) | birthDate ≤ bugün − 15 yıl; hireDate ≤ bugün; hireDate > birthDate | |
| UpdateEmployee | (Create ile aynı, şifre hariç) + managerId ≠ id | | "Çalışan kendi yöneticisi olamaz." |
| CreateLeaveType | code | `@NotBlank`, `@Pattern([A-Z][A-Z_]{1,29})` | |
| | name | `@NotBlank`, `@Size(max=50)` | |
| | deductsFromBalance | `@NotNull` | |
| | annualLimitDays | 0–365, en fazla 1 ondalık; `deductsFromBalance=false` ise boş olmalı (Validator) | |
| UpdateLeaveType | name, annualLimitDays, active | name zorunlu ≤50; limit aynı sınırlar; `active` `@NotNull`; bakiyeden düşmeyen türde limit dolu → **Handler'da** 400 | |
| GetMyBalances / GetEmployeeBalances | year | `@Min(2000)`, `@Max(2100)`, boşsa bu yıl | |
| RunAnnualAccrual | year | `@NotNull`; bu yıl veya gelecek yıl | |
| RunCarryOver | fromYear | `@NotNull`; = geçen yıl | |
| SubmitLeave | leaveTypeId | `@NotNull`, `@Positive` | |
| | startDate, endDate | `@NotNull`; end ≥ start; aynı yıl; start ≥ bugün | |
| | reason | `@Size(max=500)`, isteğe bağlı (boşluk → null) | |
| | (Handler) | iş günü 0 → 400 `endDate`; > 30 → 400 `endDate` | |
| RejectLeave | reason | `@Size(max=500)`; boş/boşluk → 400 (Validator) | |
| CancelLeave / RequestLeaveCancellation | reason | `@NotBlank`, `@Size(max=500)` | |
| RejectLeaveCancellation | reason | `@Size(max=500)`, isteğe bağlı; gövde de isteğe bağlı | |
| SearchLeaveHistory | from, to | ISO tarih; to ≥ from (Validator) | |
| | departmentId, employeeId | `@Positive` | |
| | status | `LeaveRequestStatus` enum (geçersiz değer → 400 `BAD_REQUEST`) | |

---

## 8. Veritabanı yapısı ve ilişkiler

Şema `leave_mgmt`, 9 tablo (`db/scripts/01_schema.sql`). Bütün tablolarda `created_at`, `updated_at`; RLS açık, politika yok (`03_security.sql`; uygulama tablo sahibi kullanıcıyla bağlanır).

```
departments 1 ──< employees >── 0..1 employees (manager_id, self FK; CHECK manager_id <> id)
employees 1 ──< leave_balances >── 1 leave_types        UNIQUE(employee_id, leave_type_id, year)
employees 1 ──< leave_requests >── 1 leave_types
leave_requests >── 0..1 employees (approver_id), 0..1 employees (cancelled_by)
leave_requests 1 ──< leave_request_history >── 0..1 employees (actor_id)       (yalnızca eklenir)
leave_balances 1 ──< balance_transactions >── 0..1 leave_requests, 0..1 employees (created_by)  (yalnızca eklenir)
annual_accrual_runs >── 0..1 employees (run_by)         UNIQUE(year)
public_holidays (bağımsız, bonus, kullanılmıyor)
```

| Tablo | Öne çıkan kısıtlar |
|---|---|
| employees | `role IN (EMPLOYEE, MANAGER, HR)`; `lower(email)` tekil; `version` (iyimser kilit) |
| leave_types | `code` ve `name` tekil (harf duyarlı); `annual_limit_days numeric(4,1)` |
| leave_balances | `0 ≤ used_days ≤ entitled_days`; `version` |
| leave_requests | `end_date ≥ start_date`; `working_days > 0`; 7 durum CHECK'i; `version` (NFR-08) |
| balance_transactions | `type IN (ACCRUAL, DEDUCTION, REFUND)`; `days > 0` |

**Hazır veri:** `02_seed_leave_types.sql` → ANNUAL (düşer, sınır yok), EXCUSE (düşer, 5.0), SICK (düşmez), UNPAID (düşmez). İd'ler kurulum sırasına göre 1–4 olması beklenir, ancak test kodu id'yi sabit varsaymamalı (`GET /api/leave-types`'tan okunmalı).

**Demo verisi** (`DataSeeder`, yalnızca `dev`/`local` profili, çalışan tablosu boşsa, `DEMO_PASSWORD` doluysa): 3 departman, 2 HR (Zeynep, Murat), 2 MANAGER (Ahmet, Elif), 6 EMPLOYEE; e-postalar `ad.soyad@demo.local`; bu yılın (2026) ANNUAL + EXCUSE bakiyeleri. `annual_accrual_runs`'a kayıt yazılmaz. Rol ve kıdem çeşitliliği README "Demo Kullanıcıları" tablosundadır (Deniz: yöneticisiz; Ece: bu yıl girdi, yıllık 0 gün).

---

## 9. Test edilebilir senaryolar

Öncelik: **P1** kritik iş akışı/güvenlik · **P2** önemli kural/negatif · **P3** sınır değer/doküman. Kullanıcı adları demo verisinden: HR1=Zeynep, HR2=Murat, MGR=Ahmet (Ayşe/Can/Ece'nin yöneticisi), MGR2=Elif, EMP=Ayşe, EMP_NOMGR=Deniz.

### 9.1 Kimlik doğrulama ve profil

| ID | Senaryo | Beklenen | Öncelik |
|---|---|---|---|
| AUTH-01 | Geçerli e-posta/şifre ile giriş | 200; `tokenType=Bearer`; `expiresAt` ≈ şimdi+60 dk; `employee` şifre içermiyor | P1 |
| AUTH-02 | E-posta büyük harfli (`AYSE.DEMIR@demo.local`) | 200 | P3 |
| AUTH-03 | Yanlış şifre / kayıtlı olmayan e-posta | Her ikisi 401 `INVALID_CREDENTIALS`, aynı mesaj | P1 |
| AUTH-04 | Pasif çalışanın doğru şifreyle girişi | 401 `INVALID_CREDENTIALS` | P1 |
| AUTH-05 | Boş gövde alanları / geçersiz e-posta / 121 karakter e-posta / 73 karakter şifre | 400 `VALIDATION_FAILED`, ilgili `fieldErrors` | P2 |
| AUTH-06 | Bozuk JSON, `Content-Type: text/plain` | 400 `BAD_REQUEST` / 415 | P3 |
| AUTH-07 | Korumalı adres token'sız / bozuk imzalı / süresi dolmuş token | 401 `AUTHENTICATION_REQUIRED`, `WWW-Authenticate: Bearer` | P1 |
| AUTH-08 | `GET /api/me` | 200, token sahibinin bilgileri, yönetici `EmployeeRef` | P1 |
| AUTH-09 | Şifre değiştir (doğru mevcut şifre) → eski şifreyle giriş 401, yenisiyle 200 | 204 | P1 |
| AUTH-10 | Mevcut şifre yanlış | 422 `WRONG_CURRENT_PASSWORD` | P2 |
| AUTH-11 | Yeni şifre = mevcut / 7 karakter | 400 `newPassword` | P2 |
| AUTH-12 | Şifre değiştikten sonra eski token hâlâ geçerli mi | 200 (bilinen tasarım, K-8) — belgelemek için | P3 |
| AUTH-13 | `/actuator/health`, `/v3/api-docs` token'sız | 200 | P3 |

### 9.2 Rol yetkisi (403 matrisi)

| ID | Senaryo | Beklenen | Öncelik |
|---|---|---|---|
| ROLE-01 | EMPLOYEE → tüm HR-only adresler (#5–11, 14, 15, 17, 18, 31) | 403 `ACTION_NOT_ALLOWED` | P1 |
| ROLE-02 | EMPLOYEE → `pending`, `approve`, `reject`, `cancel`, `cancel-request/approve|reject`, `employees/{id}/leave-balances` | 403 | P1 |
| ROLE-03 | MANAGER → HR-only adresler | 403 | P1 |
| ROLE-04 | Her rol → "Herkes" adresleri | 2xx (rol kontrolünü geçer) | P2 |

### 9.3 Organizasyon (departman, çalışan)

| ID | Senaryo | Beklenen | Öncelik |
|---|---|---|---|
| DEP-01 | Departman listele varsayılan sayfa | 200, `size=20`, ada göre sıralı | P2 |
| DEP-02 | `size=101`, `size=0`, `page=-1` | 400 | P3 |
| DEP-03 | Departman ekle | 201, `Location: /api/departments/{id}` | P1 |
| DEP-04 | Aynı ad farklı harf büyüklüğüyle (`satış`/`SATIŞ`) ⚠ Türkçe İ/ı tuzağı | 409 `DUPLICATE_VALUE` (ASCII adla test edin) | P2 |
| DEP-05 | Ad boş / 101 karakter / sadece boşluk | 400 | P2 |
| DEP-06 | Olmayan departmanı güncelle | 404 `DEPARTMENT_NOT_FOUND` | P2 |
| EMP-01 | Çalışan ekle (yöneticili) | 201; `Location`; `balances` = ANNUAL (kıdeme göre) + EXCUSE 5 | P1 |
| EMP-02 | Bu yıl işe giren çalışan | ANNUAL `entitledDays=0`, EXCUSE 5 | P2 |
| EMP-03 | Yaş koruması (≤18 veya ≥50, kıdem ≥1) | ANNUAL 20 | P2 |
| EMP-04 | Var olan e-posta (farklı harf büyüklüğü) | 409 | P1 |
| EMP-05 | Olmayan departman / yönetici | 404 | P2 |
| EMP-06 | 15 yaşından küçük, gelecek işe giriş, işe giriş ≤ doğum | 400 `birthDate`/`hireDate` | P2 |
| EMP-07 | Yeni çalışan ilk şifreyle giriş yapabilir | 200 | P1 |
| EMP-08 | Listele `departmentId` + `active` filtreleri; olmayan departman | 200, boş sayfa | P2 |
| EMP-09 | Detay: pasif çalışan da görünür; olmayan id | 200 / 404 | P2 |
| EMP-10 | Güncelle: e-posta başka çalışanda | 409 | P2 |
| EMP-11 | Güncelle: kendisini yönetici yapma | 400 `managerId` | P2 |
| EMP-12 | Güncelle: A, B'nin yöneticisiyken B'yi A'nın yöneticisi yapma | 422 `MANAGER_CYCLE` | P2 |
| EMP-13 | 2 aktif İK varken birini pasife alma / rolünü değiştirme | 422 `MINIMUM_ACTIVE_HR_REQUIRED` | P1 |
| EMP-14 | 3 aktif İK varken birini pasife alma | 200 | P2 |
| EMP-15 | Pasife alma iki kez | İkisi de 200, `active=false` | P3 |
| EMP-16 | Pasife alınan çalışan giriş yapamaz | 401 | P1 |

### 9.4 İzin türleri

| ID | Senaryo | Beklenen | Öncelik |
|---|---|---|---|
| LT-01 | Listele | 200; 4 hazır tür; pasifler dahil, id sırası | P1 |
| LT-02 | Ekle (`MARRIAGE_LEAVE`, düşer, 3 gün) | 201, `active=true` | P2 |
| LT-03 | Kod küçük harf / tek harf / 31 karakter / rakam | 400 `code` | P2 |
| LT-04 | Bakiyeden düşmeyen türe limit | 400 `annualLimitDays` | P2 |
| LT-05 | Limit -1, 365.1, 2.55 | 400 | P3 |
| LT-06 | Var olan kod / ad | 409 | P2 |
| LT-07 | Güncelle: pasif yap → bu türle talep | 422 `LEAVE_TYPE_INACTIVE` | P1 |
| LT-08 | Güncelle: SICK'e limit | 400 (Handler'dan) | P2 |
| LT-09 | Güncelle: olmayan id / başka türün adı | 404 / 409 | P2 |

### 9.5 Bakiye, hak ediş, devir

| ID | Senaryo | Beklenen | Öncelik |
|---|---|---|---|
| BAL-01 | Kendi bakiyem (yıl yok) | 200, `year=2026`, `remainingDays = entitled − used` | P1 |
| BAL-02 | Kendi bakiyem `year=1999` / `2101` / `abc` | 400 / 400 / 400 `BAD_REQUEST` | P3 |
| BAL-03 | Açılmamış yıl (`year=2030`) | 200, `balances: []` | P3 |
| BAL-04 | MANAGER kendi ekibinden birinin bakiyesi | 200 | P1 |
| BAL-05 | MANAGER başka ekipten birinin / kendi yöneticisinin bakiyesi | 403 | P1 |
| BAL-06 | HR herkesin bakiyesi; olmayan çalışan | 200 / 404 | P2 |
| ACC-01 | Hak ediş `year=2027` (gelecek yıl) | 201; aktif çalışanlara 2027 bakiyeleri | P1 |
| ACC-02 | Aynı yıl ikinci kez | 409 `ACCRUAL_ALREADY_RUN`, hiçbir şey değişmez | P1 |
| ACC-03 | `year` yok / 2025 / 2028 | 400 | P2 |
| ACC-04 | `year=2026` (demo bakiyeleri var) | 201, herkes `skippedEmployees` | P3 |
| CO-01 | Devir `fromYear=2025`, 2026 hak edişi çalışmamış | 409 `ACCRUAL_NOT_RUN` | P2 |
| CO-02 | `fromYear` ≠ 2025 | 400 | P2 |
| CO-03 | Gerçek devir (kalan gün aktarımı) | ⚠ Bugünün tarihiyle anlamlı test edilemez (bkz. §13.4) | P3 |

### 9.6 İzin talebi ve onay

| ID | Senaryo | Beklenen | Öncelik |
|---|---|---|---|
| LR-01 | ANNUAL talep, Cuma–Salı | 201; `workingDays=3`; `PENDING`; geçmişte 1 satır (`fromStatus=null`) | P1 |
| LR-02 | Geçmiş başlangıç tarihi | 400 `startDate` | P1 |
| LR-03 | Bitiş < başlangıç / yıl aşan aralık | 400 `endDate` | P2 |
| LR-04 | Yalnızca hafta sonu | 400 `endDate` (iş günü yok) | P2 |
| LR-05 | 31 iş günü / tam 30 iş günü | 400 / 201 (bakiye yetiyorsa) | P2 |
| LR-06 | Çakışan ikinci talep (kısmi ve tam) | 409 `OVERLAPPING_LEAVE_REQUEST` | P1 |
| LR-07 | Geri çekilmiş/reddedilmiş talebin tarihleri | 201 (engellemez) | P2 |
| LR-08 | Bakiyeyi aşan ANNUAL talep | 422 `INSUFFICIENT_BALANCE` (mesajda talep/kalan gün) | P1 |
| LR-09 | EXCUSE: 3 + 3 gün (ilk PENDING iken) | İkincisi 422 `EXCUSE_LEAVE_LIMIT_EXCEEDED` | P1 |
| LR-10 | SICK/UNPAID, bakiye olmadan | 201; onayda bakiye değişmez | P2 |
| LR-11 | Olmayan izin türü / `leaveTypeId=0` | 404 / 400 | P2 |
| LR-12 | 2027 tarihli ANNUAL talep, 2027 hak edişi yok | **404 `LEAVE_BALANCE_NOT_FOUND`** ⚠ (Swagger'da yok) | P2 |
| LR-13 | `reason` 501 karakter | 400 | P3 |
| LR-14 | Kendi taleplerim + `status` filtresi + sıralama | 200; yalnızca kendi talepleri | P1 |
| LR-15 | Detay: sahibi, yöneticisi, HR | 200, `history` eskiden yeniye | P1 |
| LR-16 | Detay: başka ekipten çalışan / yönetici | 403 | P1 |
| LR-17 | Geri çek: sahibi PENDING | 200 `WITHDRAWN`; bakiye değişmez | P1 |
| LR-18 | Geri çek: yönetici başkasının talebi | 403 | P1 |
| LR-19 | Geri çek: APPROVED / WITHDRAWN talep | 409 | P2 |
| APR-01 | Pending: MGR yalnızca ekibini görür; HR yöneticisiz çalışanları ve diğer İK'ları görür, kendi talebini görmez | 200 | P1 |
| APR-02 | MGR ekibinin talebini onaylar | 200 `APPROVED`; `approver`, `decidedAt`; bakiye düşer; `balance_transactions` DEDUCTION | P1 |
| APR-03 | Başka yönetici onaylar | 403 `ACTION_NOT_ALLOWED` | P1 |
| APR-04 | Yöneticisi aktifken HR onaylar | 403 | P1 |
| APR-05 | Yöneticisiz çalışan (Deniz) → HR onaylar | 200 | P1 |
| APR-06 | HR1 kendi talebini onaylar / HR2 onaylar | 403 `SELF_APPROVAL_NOT_ALLOWED` / 200 | P1 |
| APR-07 | Onayda bakiye yetmiyor (aynı bakiyeye iki talep) | 422; talep PENDING kalır; geçmiş ve hareket oluşmaz (T1) | P1 |
| APR-08 | Onaylı/reddedilmiş talebi tekrar onayla | 409 | P2 |
| APR-09 | Aynı talebe eşzamanlı iki onay | Biri 200, diğeri 409 (`CONCURRENT_UPDATE` veya `INVALID_STATUS_TRANSITION`) | P2 |
| REJ-01 | Gerekçeyle red | 200 `REJECTED`, `decisionNote`; bakiye değişmez | P1 |
| REJ-02 | Gerekçe yok / boşluk / gövde yok | 400 `VALIDATION_FAILED` / 400 / 400 `BAD_REQUEST` | P2 |

### 9.7 İptal akışları

| ID | Senaryo | Beklenen | Öncelik |
|---|---|---|---|
| CAN-01 | MGR onaylı izni şirket adına iptal eder | 200 `CANCELLED`; gün iade (REFUND) | P1 |
| CAN-02 | Gerekçe yok | 400 | P2 |
| CAN-03 | PENDING talebi iptal | 409 | P2 |
| CAN-04 | Başlamış izin (start ≤ bugün) | 409 | P1 |
| CAN-05 | HR, yöneticisi olan çalışanın iznini iptal | 403 | P2 |
| CAN-06 | HR kendi iznini şirket adına iptal | 403 `SELF_APPROVAL_NOT_ALLOWED` | P2 |
| CR-01 | Sahibi iptal talebi açar | 200 `CANCEL_REQUESTED`; gün iade **edilmez** | P1 |
| CR-02 | Başkası iptal talebi açar (yönetici dahil) | 403 | P1 |
| CR-03 | PENDING talep / başlamış izin | 409 | P2 |
| CR-04 | Pending listesinde `kind=CANCELLATION_REQUEST`, ≤ 3 gün kala `urgent=true` | 200 | P2 |
| CR-05 | Onaylayıcı kabul eder | 200 `CANCELLED`; gün iade | P1 |
| CR-06 | Sahibi kendi iptal talebini kabul etmeye çalışır (MANAGER/HR rolündeyse) | 403 `SELF_APPROVAL_NOT_ALLOWED` | P2 |
| CR-07 | Onaylayıcı reddeder (gövdesiz ve açıklamalı) | 200 `APPROVED`; gün iade yok | P1 |
| CR-08 | Sahibi vazgeçer | 200 `APPROVED` | P1 |
| CR-09 | Açık iptal talebi yokken kabul/ret/vazgeç | 409 | P2 |
| CR-10 | CANCEL_REQUESTED iken şirket adına iptal | 200 `CANCELLED` | P3 |

### 9.8 Şirket izin geçmişi

| ID | Senaryo | Beklenen | Öncelik |
|---|---|---|---|
| HIS-01 | Filtresiz | 200, en yeni önce | P1 |
| HIS-02 | `from`/`to` (to günü dahil), `departmentId`, `status`, `employeeId`, kombinasyon | 200, doğru süzme | P2 |
| HIS-03 | `to < from` | 400 `to` | P2 |
| HIS-04 | `from=01.12.2026`, `status=FOO` | 400 `BAD_REQUEST` | P3 |

### 9.9 Genel / çapraz

| ID | Senaryo | Beklenen | Öncelik |
|---|---|---|---|
| GEN-01 | Her hata cevabı aynı 6 alanı taşır; stack trace / sınıf adı yok | ✔ | P1 |
| GEN-02 | `DELETE /api/departments/1` (desteklenmeyen metot) | 405 `METHOD_NOT_ALLOWED` | P3 |
| GEN-03 | Olmayan adres | 404 `NOT_FOUND` | P3 |
| GEN-04 | `{id}` = `abc` / `0` / `-1` | 400 `BAD_REQUEST` / 400 `VALIDATION_FAILED` | P3 |
| GEN-05 | Cevap süreleri (temel performans eşiği) | ❓ eşik tanımlı değil | P3 |

**Uçtan uca akışlar (smoke):** (1) Talep → onay → bakiye düştü → iptal talebi → kabul → bakiye iade → İK geçmişinde 4 satır. (2) Talep → red → aynı tarihe yeni talep 201. (3) İK çalışan ekler → çalışan giriş yapar → talep açar → yöneticisi onaylar.

---

## 10. Swagger ile kaynak kod karşılaştırması

Swagger açıklamaları `api/docs/*Api.java` arayüzlerinde, genel açıklama `OpenApiConfig`'tedir. Örneklerin alan adları `OpenApiDocumentationTest` ile Response record'larına bağlıdır. **Swagger çıktısını canlı almadım** (istek gönderme yasağı); karşılaştırma kaynak koddaki anotasyonlar üzerinden yapıldı.

| # | Konu | Swagger | Kod | Durum |
|---|---|---|---|---|
| S-1 | **Auth endpoint'leri** (`/api/auth/login`, `/api/me`, `/api/me/password`) | `AuthApi` arayüzü **yok**: tag, açıklama, örnek, `@ApiResponse` yok; springdoc varsayılanı üretilir | 200/401/400 (login), 204/400/422 (şifre) | ⚠ Belgelenmemiş |
| S-2 | Login adresinin güvenlik gereksinimi | Global `bearerAuth` her operasyona eklenir → login'de kilit simgesi | Login açık | ⚠ Yanıltıcı |
| S-3 | `POST /api/leave-requests` 404 | "İzin türü yok" | Ayrıca `LEAVE_BALANCE_NOT_FOUND` (o yıl bakiye yoksa) | ⚠ Eksik |
| S-4 | `POST /{id}/approve` 409 | "Talep bekleyen değil veya aynı anda başka bir işlem" | Ayrıca "bitiş tarihi geçmiş talep onaylanamaz" | ⚠ Eksik |
| S-5 | `POST /{id}/approve` 404 | "İzin talebi yok" | Ayrıca `LEAVE_BALANCE_NOT_FOUND` olabilir | ⚠ Eksik |
| S-6 | Path `{id}` ≤ 0 → 400 | Detay, withdraw, approve, get/deactivate employee, cancel-request/approve/withdraw işlemlerinde 400 yanıtı yok | `@Positive` → 400 | ⚠ Eksik |
| S-7 | `cancel-request/reject` 400 | Yok | `reason` > 500 → 400 | ⚠ Eksik |
| S-8 | Accrual / carry-over 422 `INACTIVE_EMPLOYEE` | Yok | Var (pasif İK eski token'la) | ⚠ Eksik (düşük olasılık) |
| S-9 | `PUT /api/leave-types/{id}` 400 | "Alanlardan biri geçersiz" | Bakiyeden düşmeyen türe limit → Handler'dan 400 | ✔ Kapsanıyor |
| S-10 | Tip uyuşmazlığı 400 biçimi | "400 doğrulama" | `code=BAD_REQUEST`, `fieldErrors` boş | ⚠ Açıklama yetersiz |
| S-11 | Durum kodları özeti (`OpenApiConfig.DESCRIPTION`) | 200/201/400/401/403/404/409/422 | 204 (şifre), 405/415, 500 de var | ⚠ Küçük eksik |
| S-12 | Token süresi | "Token 60 dakika geçerlidir" (sabit metin) | `JWT_EXPIRATION_MINUTES` ile değişir | ⚠ Küçük |
| S-13 | Diğer endpoint'lerin adres, metot, parametre, başarılı kod ve rol açıklamaları | — | — | ✔ Uyumlu |

---

## 11. Eksik veya çelişkili API tanımları ve riskler

Bunlar **varsayım değil, kodda gördüğüm davranışlardır**; hata olup olmadıkları iş kuralına bağlıdır. Test aşamasında doğrulanmaları önerilir.

| # | Bulgu | Kanıt | Etki | Tür |
|---|---|---|---|---|
| R-1 | **Pasif İK'nın eski token'ı** süre dolana kadar İK işlemlerini (çalışan ekle/güncelle/pasife al, departman, izin türü, geçmiş) yapabilir. Yalnızca submit, şifre, hak ediş ve devir `isActive` kontrol ediyor; onay/ret/iptal `ApprovalRoute.allows` ile engelleniyor. | `CreateEmployeeHandler`, `UpdateEmployeeHandler`, `DeactivateEmployeeHandler`… | Güvenlik | ⚠ Risk |
| R-2 | **Rol değişikliği token'a yansımaz.** HR → EMPLOYEE yapılan kişinin token'ındaki `role=HR` claim'i 60 dk boyunca HR yetkisi verir (`@PreAuthorize` yalnızca token'a bakar). | `SecurityConfig.jwtAuthenticationConverter` | Güvenlik | ⚠ Risk |
| R-3 | **Yönetici olarak atanan kişinin rolü kontrol edilmiyor.** `managerId` EMPLOYEE rollü biri olabilir; bu durumda ekibin talepleri ona yönlenir ama `@PreAuthorize(MANAGER,HR)` onu engeller, İK da karar veremez → talepler **kimse tarafından onaylanamaz**. Aynısı, ekibi olan MANAGER'ın rolü EMPLOYEE'ye çevrildiğinde de olur. | `CreateEmployeeHandler`, `ApproverResolver` | İş akışı | ❓ Kural belirsiz |
| R-4 | Pasif bir kişi `managerId` olarak atanabiliyor (yönetici aktiflik kontrolü yok). Akış İK'ya düştüğü için kilitlenme yok. | `CreateEmployeeHandler` | Veri kalitesi | ❓ |
| R-5 | **Yıllık sınırı boş, bakiyeden düşen yeni tür** (ör. `deductsFromBalance=true`, limit null) için hiç bakiye açılmaz; bu türle her talep **404 `LEAVE_BALANCE_NOT_FOUND`** alır → tür kullanılamaz. | `LeaveBalanceService.yearlyEntitlement` | İşlevsel | ⚠ Olası hata |
| R-6 | EXCUSE türünün limiti `PUT` ile boşaltılabilir (`annualLimitDays: null`) → BR-04 sınırı ortadan kalkar; bakiye 5 gün kalır. Ayrıca `PUT`'ta limit alanı gönderilmezse null'a çekilir (kısmi güncelleme değil). | `UpdateLeaveTypeHandler` | İş kuralı | ❓ |
| R-7 | Yeni yıl talepleri: 2027 hak edişi çalışmadan 2027 tarihli ANNUAL/EXCUSE talep 404 alır. Mesaj ("İzin bakiyesi bulunamadı") kullanıcıyı yönlendirmiyor. | `SubmitLeaveHandler` | Kullanılabilirlik | ⚠ |
| R-8 | Çakışma kontrolü kilitsiz: aynı çalışan aynı anda iki çakışan talep gönderirse ikisi de 201 alabilir (DB'de çakışma kısıtı yok). | `existsOverlapping` | Eşzamanlılık | ⚠ Risk (test edilebilir) |
| R-9 | Cevap sarmalayıcı adları tutarsız: `leave` (talep modülü) vs `leaveRequest` (iptal modülü). | Response record'ları | API tasarımı | ⚠ |
| R-10 | İzin türü adı tekilliği **harf duyarlı** (`existsByName`, DB `unique(name)`), departman adı **harf duyarsız**. | Handler'lar | Tutarlılık | ❓ |
| R-11 | Login'de e-posta `strip()` Handler'da yapılıyor ama `@Email` ham değere uygulanıyor; baş/son boşluklu e-posta 400 alabilir. | `LoginRequest` | Küçük | ⚠ Doğrulanmalı |
| R-12 | `REQUIREMENTS.md`'de FR-12, FR-13, FR-26, FR-32, FR-34, BR-11, BR-12, NFR-04, NFR-11 **⬜ (karşılanmadı)** görünüyor; kod ve `TEST_PLAN.md` bunları ✅ gösteriyor. Özet sayıları da eski. | `docs/REQUIREMENTS.md` | Doküman | ⚠ Çelişki |
| R-13 | `REQUIREMENTS.md` ve `TEST_PLAN.md`, "analiz dokümanı"na ve "plan" bölümlerine (K-2, K-3, K-8, K-11, 8.2) atıf yapıyor; bu dokümanlar repoda yok. | `docs/*` | Kaynak eksik | ❓ |
| R-14 | Bonus endpoint'ler (FR-36/37/38) gereksinim listesinde adresleriyle var, kodda yok. | `REQUIREMENTS.md` | Kapsam | Bilgi |
| R-15 | `Claude outputs/` klasöründe farklı içerikli `REQUIREMENTS.md`, `PROJECT_CONTEXT.md`, `DATABASE_DESIGN.md` kopyaları var; hangisinin güncel olduğu belirsiz. Bu analizde yalnızca `docs/` esas alındı. | Dosya sistemi | Doküman | ❓ |

---

## 12. Mevcut test altyapısı

| Konu | Durum |
|---|---|
| Çerçeve | JUnit 5, AssertJ, Mockito (`spring-boot-starter-test`), `spring-boot-starter-security-test` |
| Veritabanı | Testcontainers PostgreSQL 17 (`@ServiceConnection`), aynı `db/scripts/*.sql` ile kurulur; her test öncesi tablolar boşaltılır (`AbstractIntegrationTest`, `DatabaseResetTest`) |
| Profil | `application-test.yml`: sahte JWT anahtarı, zamanlayıcı kapalı, log WARN |
| HTTP katmanı | **MockMvc** (`@WebMvcTest` ve `@SpringBootTest` + `springSecurity()`). **Gerçek HTTP istemcisi yok** — REST Assured, `TestRestTemplate`, `WebTestClient`, `RANDOM_PORT` kullanılmıyor; Postman/Newman koleksiyonu yok |
| Kapsam | 73 test dosyası (destek sınıfları dahil), ~449 `@Test`/`@ParameterizedTest`; JaCoCo (README: tüm kod %97.4) |
| Test verisi | `support/TestData` |
| CI | GitHub Actions `./mvnw verify` (`.github/workflows/build.yml`) |
| Ön koşul | Java 21 + çalışan Docker |
| Sabit saat | Testlerde `Clock` sabitlenir; **çalışan uygulamada sabitlenemez** (bkz. §13.4) |

**Sonuç:** Mevcut testler iş kurallarını MockMvc ile çok iyi kapsıyor. Bu projenin hedefi olan **gerçek HTTP istekleriyle (çalışan sunucuya karşı) kara kutu API testi** için ayrı bir katman gerekiyor; mevcut testler değiştirilmeden yanına eklenebilir.

---

## 13. Test ortamı için gerekli hazırlıklar

### 13.1 Ortam seçimi ⚠

| Seçenek | Profil | Veritabanı | Değerlendirme |
|---|---|---|---|
| A | `dev` | **Ortak Supabase** (4 kişi kullanıyor) | Testler veri yazacağı için **önerilmez** |
| B | `local` | Docker `local-db` (postgres:17-alpine, port 5433), aynı SQL scriptleri | **Önerilen**: izole, sıfırlanabilir, demo verisi yüklenir |
| C | Testcontainers + `@SpringBootTest(RANDOM_PORT)` | Geçici konteyner | Test kodu içinde tam izolasyon; ancak demo verisi yok (`test` profili) |

### 13.2 Gerekli adımlar (onayınızdan sonra)

1. Docker Desktop çalışıyor olmalı.
2. `.env` içinde `JWT_SECRET` (≥ 32 bayt), `DEMO_PASSWORD`, `LOCAL_DB_PASSWORD`, `SPRING_PROFILES_ACTIVE=local` dolu olmalı (değerleri ben okumayacağım; testler ortam değişkeninden almalı).
3. `docker compose --profile app --profile local-db up -d --build` → `GET /actuator/health` = `UP`.
4. Demo verisi yalnızca **çalışan tablosu boşsa** yüklenir: her tam koşu öncesi `local_db_data` volume'ü silinip yeniden kurulmalı (veri sıfırlama stratejisi).
5. Test istemcisi seçimi (❓ §14).
6. Rapor biçimi seçimi (❓ §14).

### 13.3 Test verisi stratejisi

- Demo kullanıcıları: 2 HR, 2 MANAGER, 6 EMPLOYEE — rol/onaylayıcı senaryolarının çoğu için yeterli.
- Testlerin birbirini etkilememesi için her test kendi çalışanını `POST /api/employees` ile oluşturmalı (benzersiz e-posta: `qa+<zaman>@test.local`). Bu çalışanların şifresini test kodu üretir.
- İzin türü id'leri `GET /api/leave-types`'tan koda göre okunmalı.
- BR-13 testleri için 3. bir HR eklenip sonra pasife alınması gerekir (demo verisinde 2 HR var; yanlışlıkla pasife almak demo İK'larını kilitleyebilir).

### 13.4 Tarihe bağlı kısıtlar (bugün **Salı, 01.12.2026**)

- Talep başlangıcı ≥ bugün **ve** aynı takvim yılı olmalı → 2026 için yalnızca **Aralık** kalıyor (≈ 22 iş günü). Çakışmaları önlemek için her test farklı çalışan kullanmalı.
- İptal/iptal talebi için izin **yarından itibaren** başlamalı.
- 2027 tarihli talepler için önce `POST /api/leave-balances/accruals?year=2027` çalışmalı (yalnızca **bir kez** çalışabilir; ortam sıfırlanmadan tekrar edilemez).
- **Devir (BR-12):** yalnızca `fromYear=2025` kabul edilir; demo verisinde 2025 bakiyesi yok → anlamlı devir HTTP ile test edilemez (yalnızca 400/409 yolları).
- **Gece görevi (T5 / BR-18):** iptal talebi yalnızca başlamamış izne açılır, sonuçsuz yapılması için başlangıç gününün gelmesi gerekir → aynı gün içinde HTTP ile test edilemez. Mevcut entegrasyon testleri kapsıyor.
- Bitiş tarihi geçmiş talebi onaylama (K-11) da aynı nedenle HTTP ile kurulamaz.
- Saat dilimi: sunucu `Europe/Istanbul`; test makinesi farklı dilimdeyse gün sınırında (00:00–03:00 UTC) tarih beklentileri kayabilir.

### 13.5 Kapsam dışı önerilenler

Bonus endpoint'ler (FR-36/37/38), BR-02 (resmi tatil), SonarQube, yük/performans testi (eşik tanımlı değil), Payara dağıtımı.

---

## 14. Açık sorular

Sonraki aşamaya geçmeden önce yanıtlamanız gerekenler:

1. **Analiz dokümanı:** `REQUIREMENTS.md` ve `TEST_PLAN.md`'nin atıf yaptığı proje analiz/gereksinim dokümanı ve "plan" (K-2, K-3, K-8, K-11 maddeleri) repoda yok. Paylaşabilir misiniz? Paylaşmazsanız `docs/` esas alınır.
2. **Test senaryoları:** Sağlayacağınızı belirttiğiniz test senaryoları `docs/TEST_PLAN.md` mi, yoksa ayrı bir dosya mı?
3. **Test istemcisi:** Gerçek HTTP testleri hangi araçla yazılsın — Java + REST Assured (Maven'e test bağımlılığı eklenir), Postman/Newman koleksiyonu, yoksa başka bir araç?
4. **Ortam:** `local` profili + Docker `local-db` (önerilen) kullanılabilir mi? Supabase (`dev`) kesinlikle kullanılmasın mı?
5. **Rapor biçimi:** Markdown, HTML (ör. Allure / Newman htmlextra) veya her ikisi?
6. **§11'deki R-3, R-5, R-6, R-10 belirsizlikleri:** Beklenen davranış nedir? Bunlar test aşamasında "hata" olarak mı raporlansın, yoksa "gözlem" olarak mı?
7. **Kapsam:** §9'daki 116 senaryonun 98'i P1+P2; bu set ilk tur için uygun mu, yoksa önce P1 smoke seti mi?
8. **Çalışma dalı:** Testler mevcut `test/balance-endpoints-in-swagger` dalına mı, yeni bir dala mı eklensin?
