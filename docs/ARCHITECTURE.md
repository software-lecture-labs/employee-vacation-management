# Mimari

Bu doküman uygulamanın nasıl bölündüğünü anlatır: katmanlar, paketler, bir use case'in
yapısı ve bir isteğin baştan sona izlediği yol. Mimari kararların gerekçeleri ve düşünülen
alternatifler [`TECHNICAL_DECISIONS.md`](TECHNICAL_DECISIONS.md)'dedir; burada yalnızca
ilgili karar numarasına (K1, K2…) bağlantı verilir.

- Veritabanı tabloları ve ilişkileri: [`DATABASE_DESIGN.md`](DATABASE_DESIGN.md)
- Testlerin yapısı: [`TEST_PLAN.md`](TEST_PLAN.md)

---

## 1. Genel bakış

Uygulama tek bir Spring Boot 4.1 (Java 21) uygulamasıdır; arayüzü yoktur, bütün işlemler REST
uç noktalarıyla (Swagger UI'dan) yapılır. Veri PostgreSQL'de (Supabase) durur.

Kod dört katmana ayrılır. Her katmanın tek bir sorusu vardır:

| Katman | Paket | Sorusu | İçinde ne var |
|---|---|---|---|
| **Giriş** | `api` | İstek nereden geldi, cevap nasıl gidecek? | REST Controller'lar, hata dönüştürücü, Swagger açıklamaları |
| **Uygulama** | `application` | Kullanıcı ne yapmak istiyor? | Use case'ler (Request / Response / Handler / Validator), mediator, cevap görünümleri |
| **Alan** | `domain` | İş kuralı ne diyor? | Entity'ler ve durum geçişleri, kural sınıfları (politikalar), alan servisleri, hata kodları |
| **Altyapı** | `infrastructure` | Teknik olarak nasıl yapılır? | Repository'ler, JWT güvenliği, yapılandırma, demo verisi |

```mermaid
flowchart TB
    client["İstemci<br/>(Swagger UI, Postman)"]
    subgraph api["api — giriş"]
        ctrl["Controller'lar<br/>(EmployeeController, LeaveCancellationController…)"]
        advice["GlobalExceptionHandler"]
        docs["Swagger arayüzleri<br/>(EmployeeApi…)"]
    end
    subgraph application["application — use case'ler"]
        med["Mediator<br/>(SpringMediator)"]
        uc["Use case dörtlüsü<br/>Request · Validator · Handler · Response"]
        view["View / Mapper<br/>(EmployeeView, LeaveRequestMapper)"]
        ports["Arayüzler<br/>CurrentUserProvider · AccessTokenIssuer"]
    end
    subgraph domain["domain — iş kuralları"]
        model["Entity'ler<br/>(LeaveRequest, LeaveBalance…)"]
        policy["Politikalar<br/>(ApproverResolver, EntitlementPolicy, WorkingDayCalculator)"]
        service["Alan servisleri<br/>(LeaveBalanceService, LeaveHistoryService)"]
        exc["ErrorCode · BusinessException"]
    end
    subgraph infra["infrastructure — teknik"]
        repo["Spring Data repository'leri"]
        sec["JWT güvenliği<br/>(SecurityConfig, JwtTokenService, JwtCurrentUserProvider)"]
        cfg["ClockConfig · OpenApiConfig · DataSeeder"]
        job["CancellationExpiryJob<br/>(her gece 00:05)"]
    end
    db[("PostgreSQL<br/>şema leave_mgmt")]

    client -->|HTTP + Bearer token| sec
    sec --> ctrl
    ctrl -->|"mediator.send(request)"| med
    med --> uc
    uc --> model
    uc --> policy
    uc --> service
    uc --> view
    uc --> ports
    service --> repo
    uc --> repo
    sec -. uygular .-> ports
    job -->|"mediator.send"| med
    repo --> db
    exc -. yakalanır .-> advice
```

**Sayılarla (30 Kasım):** 32 use case, 8 Controller, 9 entity, 9 repository, 3 SQL scripti.

---

## 2. Paket yapısı

```
com.dogus.vacation
├── api                          Giriş katmanı
│   ├── XxxController            Her kaynak için bir Controller (Employee, Department, LeaveType,
│   │                            LeaveBalance, LeaveHistory, LeaveCancellation, Auth)
│   ├── advice                   GlobalExceptionHandler, ErrorResponse (ortak hata biçimi)
│   └── docs                     XxxApi arayüzleri ve XxxExamples (Swagger açıklamaları, K11)
├── application                  Uygulama katmanı
│   ├── mediator                 Mediator, SpringMediator, Request, RequestHandler,
│   │                            RequestValidator, ValidationException
│   ├── common
│   │   ├── view                 Cevaplarda dönen record'lar (EmployeeView, BalanceView…)
│   │   ├── mapper               Entity → view çevirileri
│   │   ├── auth                 AccessTokenIssuer, IssuedToken (giriş için arayüz)
│   │   ├── CurrentUserProvider  "İsteği yapan kim?" arayüzü
│   │   └── PageResponse         Sayfalı liste cevabı (NFR-07)
│   └── usecase
│       └── <alan>/<işlem>       Her use case'in dört dosyası (bölüm 3)
│           auth, balance, cancellation, department, employee, history,
│           leaverequest, leavetype
├── domain                       Alan katmanı
│   ├── model                    Entity'ler; durum geçişleri entity metotlarında
│   │   └── enums                LeaveRequestStatus, Role, BalanceTransactionType
│   ├── policy                   Değişebilir kurallar (Strategy): WorkingDayCalculator,
│   │                            EntitlementPolicy, ApproverResolver
│   ├── service                  Birden çok use case'in ortak işi: LeaveBalanceService,
│   │                            LeaveHistoryService (transaction zorunlu, K2)
│   └── exception                ErrorCode, ErrorCategory, BusinessException ve alt sınıfları
└── infrastructure               Altyapı katmanı
    ├── persistence              Spring Data repository'leri, Specification sınıfları
    ├── security                 SecurityConfig, JwtTokenService, JwtCurrentUserProvider,
    │                            401/403 yazıcıları
    ├── config                   ClockConfig (K5), JpaAuditingConfig, OpenApiConfig
    ├── scheduler                CancellationExpiryJob: her gece 00:05'te süresi dolan iptal
    │                            taleplerini mediator üzerinden sonuçsuz yapar (T5)
    └── seed                     DataSeeder (yalnızca dev ve local profili)
```

**Paket adlandırma:** Use case paketi `application.usecase.<alan>.<işlem>` biçimindedir; alan çoğul
kaynak değil iş alanıdır (`employee`, `cancellation`), işlem bir fiildir (`create`, `approve`).
Bu kural `UseCaseStructureTest` ile denetlenir.

---

## 3. Use case yapısı

Her kullanıcı işlemi (çalışan ekle, izni iptal et, bakiyemi göster…) bir **use case**'tir ve aynı
pakette her zaman dört dosyadan oluşur:

| Dosya | Görevi | Neyi bilmez |
|---|---|---|
| `XxxRequest` (record) | İsteğin alanları ve tek alanlık kurallar (`@NotBlank`, `@Size`) | HTTP, veritabanı |
| `XxxValidator` | Alanlar arası kurallar (bitiş ≥ başlangıç gibi); veritabanına bakmaz | Veritabanı |
| `XxxHandler` | İş akışı: kayıtları bulur, yetkiyi ve durumu kontrol eder, entity metotlarını çağırır, sonucu kaydeder. **Transaction sınırı buradadır.** | HTTP, JSON |
| `XxxResponse` (record) | Cevap; entity değil, `common.view`'daki bir görünümü sarar | Entity'nin iç yapısı |

**Örnek: şirket adına izin iptali** (`application/usecase/cancellation/cancel`)

```java
// CancelLeaveRequest: alan kuralları anotasyonla; yoldaki id Controller'da eklenir
public record CancelLeaveRequest(
        @NotNull @Positive Long leaveRequestId,
        @NotBlank(message = "İptal gerekçesi zorunlu.") @Size(max = 500) String reason)
        implements Request<CancelLeaveResponse> {

    public CancelLeaveRequest withId(Long pathId) { return new CancelLeaveRequest(pathId, reason); }
}

// CancelLeaveHandler: iş akışı ve transaction
@Override
@Transactional
public CancelLeaveResponse handle(CancelLeaveRequest request) {
    Employee actor = currentUser.currentEmployee();                 // kim istiyor
    LeaveRequest leave = finder.find(request.leaveRequestId());     // yoksa 404
    approverResolver.checkCanDecide(actor, leave.getEmployee());    // BR-15, yoksa 403
    LeaveRequestStatus from = leave.getStatus();
    leave.cancel(actor, request.reason(), LocalDate.now(clock), OffsetDateTime.now(clock)); // BR-08, yoksa 409
    historyService.record(leave, from, actor, leave.getCancelReason());   // BR-16
    balanceService.refund(leave, actor);                                  // T2
    return new CancelLeaveResponse(LeaveRequestMapper.toDetailView(leave));
}

// LeaveCancellationController: iş kuralı yok, yalnızca çeviri
@PostMapping("/cancel")
@PreAuthorize("hasAnyRole('MANAGER', 'HR')")
public CancelLeaveResponse cancel(@PathVariable Long id, @RequestBody CancelLeaveRequest request) {
    return mediator.send(request.withId(id));
}
```

**Kural nereye yazılır?**

| Kural türü | Yeri | Örnek |
|---|---|---|
| Tek alan: zorunlu, uzunluk, biçim | Request'te anotasyon | Gerekçe boş olamaz, en fazla 500 karakter |
| Birden çok alan, veritabanı gerekmez | `XxxValidator` | Bitiş tarihi başlangıçtan önce olamaz (`SubmitLeaveValidator`) |
| Veritabanı gerekir | `XxxHandler` | E-posta başka çalışanda var mı; son iki İK'dan biri mi (`HrMinimumRule`) |
| Bir entity'nin kendi tutarlılığı | Entity metodu | Başlamış izin iptal edilemez (`LeaveRequest.cancel`); bakiye eksiye düşmez (`LeaveBalance.use`) |
| Değişebilecek hesap | `domain.policy` | İş günü sayımı, kıdeme göre hak, onaylayıcı sırası |
| Birden çok use case'in ortak işi | `domain.service` | Bakiye düşme ve iade (`LeaveBalanceService`), durum geçmişi (`LeaveHistoryService`) |

Handler'lar birbirini çağırmaz; ortak iş alan servisine taşınır (TECHNICAL_DECISIONS §2).

**Yeni bir use case eklemek:**

1. `application/usecase/<alan>/<işlem>` paketini aç; IntelliJ şablonları dört dosyayı birlikte
   üretir (`docs/intellij/use-case/README.md`).
2. Request'e alan kurallarını, Validator'a alanlar arası kuralları, Handler'a iş akışını yaz.
3. Controller'a bir metot ekle: isteği kur, `mediator.send(...)` de.
4. Swagger açıklamasını `api/docs/XxxApi`'ye, örnekleri `XxxExamples`'a ekle; uç noktayı
   `OpenApiDocumentationTest` listesine yaz.
5. Mediator'a, yapılandırmaya veya başka bir use case'e dokunma: Handler ve Validator bean'leri
   açılışta kendiliğinden bulunur (Open/Closed).

---

## 4. Bir isteğin yolculuğu

Örnek: yönetici Ayşe'nin onaylı iznini şirket adına iptal ediyor
(`POST /api/leave-requests/42/cancel`).

```mermaid
sequenceDiagram
    autonumber
    actor M as Yönetici (Ahmet)
    participant S as Spring Security
    participant C as LeaveCancellationController
    participant Me as SpringMediator
    participant V as Doğrulama
    participant H as CancelLeaveHandler
    participant D as LeaveRequest ve ApproverResolver
    participant Sv as Geçmiş ve bakiye servisleri
    participant DB as PostgreSQL

    M->>S: POST /cancel ve Bearer token
    S->>S: İmza, süre ve rol kontrolü (MANAGER)
    S->>C: istek
    C->>Me: send(request.withId(42))
    Me->>V: anotasyonlar, sonra CancelLeaveValidator
    alt istek geçersiz
        V-->>M: 400 VALIDATION_FAILED
    end
    Me->>H: handle(request)
    Note over H,DB: Transaction başlar
    H->>D: checkCanDecide ve leave.cancel
    alt yetki yok veya izin başlamış
        D-->>M: 403 ACTION_NOT_ALLOWED veya 409 INVALID_STATUS_TRANSITION
    end
    H->>Sv: history.record ve balance.refund
    Sv->>DB: INSERT geçmiş ve hareket, UPDATE bakiye
    Note over H,DB: Commit. Bir adım hata verirse hepsi geri alınır (T2)
    H-->>C: CancelLeaveResponse
    C-->>M: 200 ve JSON
```

**Adım adım:**

1. **Güvenlik** (`infrastructure.security`): Token yoksa veya imzası bozuksa istek Controller'a hiç
   ulaşmaz, 401 döner. Rol yetmezse `@PreAuthorize` 403 döner. Oturum tutulmaz (K6).
2. **Controller** (`api`): Yoldaki id'yi ve gövdeyi Request record'una çevirir, `mediator.send` der.
   İş kuralı içermez.
3. **Mediator** (`application.mediator`): Önce Request'teki anotasyonları, geçerse Validator'ı
   çalıştırır. Hata varsa Handler hiç çağrılmaz; hatalar 400 ile, alan alan döner (K1).
4. **Handler** (`application.usecase`): Transaction'ı başlatır, işlemi yapan kişiyi
   `CurrentUserProvider`'dan alır, kayıtları yükler, yetkiyi ve durumu kontrol eder.
5. **Alan** (`domain`): Durum geçişi entity metodunda yapılır (`leave.cancel`); geçiş geçersizse
   entity kendisi hata atar. Geçmiş ve bakiye alan servislerinde, aynı transaction içinde yazılır.
6. **Cevap:** Handler entity'yi view'a çevirir (`LeaveRequestMapper`); Controller'a entity çıkmaz.
   `open-in-view` kapalı olduğu için view transaction içinde hazırlanır (K4).
7. **Hata olursa:** Domain hataları HTTP kodu değil `ErrorCode` taşır; `GlobalExceptionHandler`
   kodu kategoriye göre HTTP durumuna çevirir (bölüm 6).

---

## 5. Alan modeli

### 5.1 Entity'ler

| Entity | Tablo | Sorumluluğu |
|---|---|---|
| `Employee` | `employees` | Çalışan, rolü (EMPLOYEE, MANAGER, HR), departmanı, yöneticisi, aktifliği |
| `Department` | `departments` | Departman adı (tekil) |
| `LeaveType` | `leave_types` | İzin türü; bakiyeden düşüp düşmediği, yıllık sınırı |
| `LeaveBalance` | `leave_balances` | Bir çalışanın bir türdeki yıllık hakkı ve kullanılan günler; `use`, `restore` |
| `BalanceTransaction` | `balance_transactions` | Bakiye hareketi: hak ediş, düşüm, iade, devir |
| `LeaveRequest` | `leave_requests` | İzin talebi ve **durum makinesi** (5.2); `@Version` ile iyimser kilit |
| `LeaveRequestHistory` | `leave_request_history` | Her durum değişikliğinin kaydı (kim, ne zaman, hangi durumdan) |
| `AnnualAccrualRun` | `annual_accrual_runs` | Yıllık hak edişin hangi yıl çalıştığı (BR-11) |
| `PublicHoliday` | `public_holidays` | Resmi tatiller (bonus, FR-38) |

Ayrıntılı tablo yapısı ve ER diyagramı: [`DATABASE_DESIGN.md`](DATABASE_DESIGN.md).

### 5.2 İzin talebinin durumları

Durum geçişleri yalnızca `LeaveRequest`'in metotlarıyla yapılır; her metot önce mevcut durumun
geçişe izin verdiğini kontrol eder (`requireStatus`), vermiyorsa
`InvalidStateTransitionException` (409) atar. Böylece hiçbir Handler durumu doğrudan değiştiremez.

```mermaid
stateDiagram-v2
    [*] --> PENDING: talep açılır
    PENDING --> APPROVED: approve (onaylayıcı)
    PENDING --> REJECTED: reject (gerekçeli)
    PENDING --> WITHDRAWN: withdraw (talep sahibi)
    APPROVED --> CANCEL_REQUESTED: requestCancellation (talep sahibi, başlamadan)
    APPROVED --> CANCELLED: cancel (yönetici / İK, başlamadan)
    CANCEL_REQUESTED --> APPROVED: rejectCancellationRequest / withdrawCancellationRequest
    CANCEL_REQUESTED --> CANCELLED: approveCancellationRequest / cancel
    CANCEL_REQUESTED --> CANCEL_REQUEST_EXPIRED: expireCancellationRequest (başlangıç günü)
    REJECTED --> [*]
    WITHDRAWN --> [*]
    CANCELLED --> [*]
    CANCEL_REQUEST_EXPIRED --> [*]
```

Son durumlar (REJECTED, WITHDRAWN, CANCELLED, CANCEL_REQUEST_EXPIRED) başka bir duruma geçemez.
Bakiye yalnızca iki noktada değişir: APPROVED'a geçişte düşülür (T1), CANCELLED'a geçişte iade
edilir (T2).

### 5.3 Politikalar (değişebilir kurallar)

| Arayüz / sınıf | Uygulama | Ne hesaplar | Değişirse |
|---|---|---|---|
| `WorkingDayCalculator` | `WeekdayWorkingDayCalculator` | İki tarih arasındaki iş günü (BR-01) | Resmi tatilli sürüm (`HolidayAwareWorkingDayCalculator`, BR-02) aynı arayüzü uygular; çağıran kod değişmez |
| `EntitlementPolicy` | `SeniorityAndAgeEntitlementPolicy` | Kıdem ve yaşa göre yıllık izin günü (FR-33) | Yeni yönetmelik yeni bir uygulama olur |
| `ApproverResolver` | — | Bir talebe kimin karar vereceği (BR-07, BR-15, BR-17) | Onay ve iptal aynı sınıfı kullanır; kural tek yerde |

İki arayüzün sözleşmesi soyut testlerle sabitlenmiştir: her yeni uygulama aynı testlerden geçmek
zorundadır (`WorkingDayCalculatorContractTest`).

---

## 6. Kesişen konular

### 6.1 Transaction

- Transaction sınırı **Handler**'ın `handle` metodudur (`@Transactional`).
- Alan servisleri (`LeaveBalanceService`, `LeaveHistoryService`) `propagation = MANDATORY` ile
  işaretlidir: transaction dışında çağrılırsa hata verirler. Böylece bakiye veya geçmiş hiçbir
  zaman işlemden bağımsız yazılamaz (K2).
- Beş transactional işlem (T1–T5) ve rollback testleri: README, "Transaction Senaryoları";
  [`TEST_PLAN.md`](TEST_PLAN.md) bölüm 6.

### 6.2 Hata yönetimi

Domain hataları HTTP'yi bilmez; bir `ErrorCode` taşır. Her kodun bir kategorisi vardır ve
`GlobalExceptionHandler` kategoriyi HTTP koduna çevirir (K3):

| Kategori | HTTP | Örnek kod |
|---|---|---|
| (doğrulama) | 400 | `VALIDATION_FAILED` + `fieldErrors` |
| `UNAUTHENTICATED` | 401 | `INVALID_CREDENTIALS` |
| `FORBIDDEN` | 403 | `ACTION_NOT_ALLOWED`, `SELF_APPROVAL_NOT_ALLOWED` |
| `NOT_FOUND` | 404 | `EMPLOYEE_NOT_FOUND`, `LEAVE_REQUEST_NOT_FOUND` |
| `CONFLICT` | 409 | `DUPLICATE_VALUE`, `INVALID_STATUS_TRANSITION` |
| `BUSINESS_RULE` | 422 | `MINIMUM_ACTIVE_HR_REQUIRED`, `MANAGER_CYCLE` |

Bütün hatalar aynı biçimde döner (`ErrorResponse`: `timestamp`, `status`, `code`, `message`,
`path`, `fieldErrors`); mesajlar Türkçedir, stack trace dönmez (NFR-05). Güvenlik katmanındaki
401/403 de aynı biçimde yazılır (`SecurityErrorWriter`).

### 6.3 Güvenlik

- `POST /api/auth/login` e-posta ve şifreyi kontrol eder (BCrypt), bir JWT (HS256) döner. Token
  çalışanın id'sini (`sub`), rolünü ve e-postasını taşır; süresi `.env`'deki ayarla belirlenir.
- Diğer bütün istekler `Authorization: Bearer …` ister; açık adresler yalnızca Swagger,
  `/v3/api-docs`, `/actuator/health` ve giriştir.
- Rol kontrolü Controller'da (`@PreAuthorize`), **kayda bağlı** yetki Handler'dadır ("bu talebe
  bu kişi mi karar verir?" → `ApproverResolver`; "talep bu kişinin mi?" → `isOwnedBy`).
- Gizli değerler (`JWT_SECRET`, veritabanı şifresi, demo şifresi) koda yazılmaz; `.env`'den
  okunur (NFR-04). Anahtar 32 bayttan kısaysa uygulama açılmaz (`JwtProperties`).

### 6.4 Bağımlılığın tersine çevrildiği iki yer

Uygulama katmanı iki teknik hizmete ihtiyaç duyar ama onları kendisi tanımlar; altyapı katmanı
uygular (Dependency Inversion):

| Arayüz (`application`) | Uygulama (`infrastructure.security`) | Neden |
|---|---|---|
| `CurrentUserProvider` | `JwtCurrentUserProvider` | Handler "isteği yapan kim?" diye sorar, JWT'yi bilmez. Testte sahtesi verilir; SOAP/gRPC'de başka bir uygulama yazılır. |
| `AccessTokenIssuer` | `JwtTokenService` | `LoginHandler` token üretimini bilmez; token biçimi değişse Handler değişmez. |

### 6.5 Zaman, sayfalama, loglama

- **Zaman:** "Bugün" her yerde `Clock` bean'inden okunur (`Europe/Istanbul`); testler sabit bir
  `Clock` verir (K5).
- **Sayfalama:** Liste dönen her uç nokta `PageResponse<T>` döner; varsayılan 20, en fazla 100
  kayıt (NFR-07). Liste sorgularında ilişkiler `@EntityGraph` ile tek sorguda yüklenir (N+1 yok).
- **Loglama:** SLF4J; önemli işlemler INFO seviyesinde (kim, hangi kayıt), şifre ve token loglanmaz
  (NFR-10). `dev` profilinde SQL ve transaction logları açıktır (rollback demosu için).

---

## 7. Katman kuralları ve bilinen sapmalar

**Kurallar:**

1. Controller'da iş kuralı yoktur; her metot bir Request kurar ve `mediator.send` der (NFR-01).
2. Entity'ler `api` katmanına çıkmaz; cevaplar `common.view` record'larıdır.
3. `application` ve `domain` paketlerinde HTTP'ye ya da Swagger'a ait import yoktur. Protokol
   değişse (SOAP, gRPC) yalnızca `api` katmanı yeniden yazılır (TECHNICAL_DECISIONS §1).
4. Handler'lar birbirini çağırmaz.
5. Her use case dört dosyadır; `UseCaseStructureTest` bunu her derlemede denetler.

**Bilerek kabul edilen sapmalar** (gerekçeleri TECHNICAL_DECISIONS §2):

| Sapma | Neden kabul edildi | Etkisi |
|---|---|---|
| Alan servisleri ve Handler'lar `infrastructure.persistence`'taki Spring Data repository'lerini doğrudan kullanır; entity'ler JPA anotasyonu taşır | Port–adapter yapısı sınıf sayısını iki-üç katına çıkarırdı; veritabanı sabit | Veritabanı değişirse `domain.model`, `domain.service` ve `persistence` etkilenir; Controller'lar etkilenmez |
| `infrastructure.security.SecurityErrorWriter`, `api.advice.ErrorResponse`'u kullanır | Güvenlik hataları (401/403) Controller'a ulaşmadan yazılır ama aynı biçimde olmalı | Hata biçimi tek sınıfta; değişirse iki yer otomatik uyumlu kalır |
| `LeaveHistoryController` filtre parametresi olarak `LeaveRequestStatus` enum'unu doğrudan alır | Ayrı bir API enum'u yalnızca kopya olurdu | Enum'a değer eklenirse Swagger'daki seçenekler de kendiliğinden güncellenir |

---

## 8. Çalışma ortamları

| Profil | Veritabanı | Demo verisi | Kullanım |
|---|---|---|---|
| (yok) | `.env`'deki `DB_URL` | Yok | Teslim, Payara/WAR |
| `dev` | Ortak Supabase | Var (tablo boşsa) | Ekibin günlük çalışması; SQL logları açık |
| `local` | Docker Compose'daki PostgreSQL | Var | İnternetsiz çalışma |
| `test` | Testcontainers PostgreSQL 17 | Yok | `./mvnw verify` |

Şema her ortamda aynı `db/scripts/*.sql` dosyalarıyla kurulur; Hibernate şemayı değiştirmez,
yalnızca entity'lerle uyumunu denetler (`ddl-auto: validate`, K7).
