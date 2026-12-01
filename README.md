# İzin Yönetim Sistemi (Employee Vacation Management)

Kolay İK'nın izin modülünün REST API klonu. Çalışan izin talebi açar, yöneticisi ya da
İK onaylar; yıllık izin hakkı kıdem ve yaşa göre hesaplanır, her bakiye ve durum
değişikliği kayıt altına alınır. Arayüz yoktur; bütün işlemler Swagger UI üzerinden
gösterilir.

**Gereksinimler ve ilerleme:** [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md)

> Bu README proje ilerledikçe doldurulan bir iskelettir. Her bölümün altında kimin,
> ne zaman dolduracağı yazar.

## Özellikler

_Her ekip üyesi kendi modülünün özelliklerini 27 Kasım'da ekler._

### Bakiye, hak ediş ve izin geçmişi

| Özellik | Uç nokta | Kim kullanır |
|---|---|---|
| İzin türlerini listeleme | `GET /api/leave-types` | Giriş yapmış herkes |
| İzin türü ekleme ve güncelleme | `POST /api/leave-types`, `PUT /api/leave-types/{id}` | İK |
| Kendi bakiyelerini görme | `GET /api/leave-balances/mine?year=` | Giriş yapmış herkes |
| Bir çalışanın bakiyelerini görme | `GET /api/employees/{id}/leave-balances?year=` | Yönetici (yalnızca kendi ekibi), İK |
| Yıllık hak edişi çalıştırma (T3) | `POST /api/leave-balances/accruals` | İK |
| Kullanılmayan yıllık izni devretme (bonus) | `POST /api/leave-balances/carry-overs?fromYear=` | İK |
| Şirket izin geçmişinde arama | `GET /api/leave-requests/history` | İK |

- **4 hazır izin türü:** Yıllık (bakiyeden düşer), Mazeret (yılda en fazla 5 gün, bakiyeden düşer), Hastalık ve
  Ücretsiz (bakiyeden düşmez). İK yeni tür ekleyebilir; türler silinmez, pasife alınır.
- **Yıllık izin hakkı** kıdem ve yaşa göre hesaplanır: ilk yıl hak yoktur; 1–5 yıl 14 gün, 6–14 yıl 20 gün,
  15 yıl ve üzeri 26 gün; 18 yaş ve altı ile 50 yaş ve üstü en az 20 gün (ilk yıl hariç). Kıdem yalnızca yıl
  farkıyla hesaplanır.
- **İzin günü** başlangıç ve bitiş dahil, yalnızca Pazartesi–Cuma sayılarak hesaplanır.
- **Her bakiye değişikliği** (hak ediş, düşüm, iade, devir) `balance_transactions` tablosuna bir hareket olarak
  yazılır; kalan gün saklanmaz, hesaplanır.
- **Her durum değişikliği** aynı transaction içinde izin geçmişine yazılır; geçmiş yazılamazsa değişiklik de
  geri alınır.
- **Yıllık hak ediş** bütün aktif çalışanlara tek transaction'da yazılır ve aynı yıl için ikinci kez
  çalıştırılamaz. Bir çalışanda hata olursa hiçbir çalışana hak yazılmaz.
- **Devir** yalnızca biten yıldan bu yıla yapılır; aynı gün iki yılda kullanılamaz ve işlem tekrar
  çalıştırılsa da bir şey değişmez.
- **Geçmiş araması** tarih aralığı, departman, durum ve çalışana göre süzülür; sayfa başına en fazla 100 kayıt.

### Kimlik, güvenlik ve gece görevi

| Özellik | Uç nokta | Kim kullanır |
|---|---|---|
| E-posta ve şifreyle giriş, JWT token | `POST /api/auth/login` | Herkese açık |
| Kendi profilini görme | `GET /api/me` | Giriş yapmış herkes |
| Kendi şifresini değiştirme (bonus) | `PUT /api/me/password` | Giriş yapmış herkes |
| Süresi dolan iptal taleplerini sonuçsuz yapma (T5) | Gece görevi, her gece 00:05 | Sistem |
| Sağlık kontrolü | `GET /actuator/health` | Herkese açık |

- **Giriş:** şifreler BCrypt ile saklanır. Kayıtlı olmayan e-posta, yanlış şifre ve pasif çalışan aynı
  cevabı alır (401 `INVALID_CREDENTIALS`); dışarıdan hangi e-postanın kayıtlı olduğu anlaşılmaz.
- **Token:** HS256 ile imzalı JWT, 60 dakika geçerli; içinde çalışan id'si, rol ve e-posta vardır.
  Doğrulamayı Spring Security'nin OAuth2 Resource Server filtresi yapar. İmzalama anahtarı yalnızca
  `.env`'deki `JWT_SECRET`'tan gelir; 32 bayttan kısaysa uygulama açılmaz.
- **Yetki:** giriş, Swagger ve sağlık adresi dışındaki her adres token ister (yoksa 401). Rol kontrolü
  `@PreAuthorize` ile yapılır (yetki yoksa 403); "bu kayıt onun mu, ekibinden mi" kontrolü Handler'dadır.
  401 ve 403 de diğer hatalarla aynı JSON biçimindedir. Her endpoint'in rol yetkisi
  `RoleBasedAuthorizationIntegrationTest`'te tek tabloda test edilir.
- **Kim olduğu:** Handler'lar giriş yapanı `CurrentUserProvider` arayüzünden alır; Spring Security'yi
  bilmez. REST yerine SOAP ya da gRPC gelse de Handler'lar değişmez.
- **Gece görevi:** her gece 00:05'te, başlangıç günü gelen ve karara bağlanmamış iptal talepleri
  sonuçsuz olur, izin onaylı olarak kullanılır. Her talep kendi transaction'ında işlenir; biri hata verirse
  sadece o geri alınır ve ertesi gece yeniden denenir (T5).

Bütün uç noktaların istek ve cevap örnekleri Swagger UI'dadır.

## Kullanılan Teknolojiler

_Doldurulacak._

## Mimari

Dört katman, bağımlılık tek yönde: `api → application → domain → infrastructure.persistence`.

| Katman | Paket | İçinde ne var |
|---|---|---|
| Giriş | `api` | REST Controller'lar (iş kuralı yok), `GlobalExceptionHandler`, Swagger arayüzleri |
| Uygulama | `application` | Mediator ve use case'ler: her biri `Request` / `Validator` / `Handler` / `Response` |
| Alan | `domain` | Entity'ler ve durum geçişleri, politikalar (iş günü, hak, onaylayıcı), alan servisleri, `ErrorCode` |
| Altyapı | `infrastructure` | Spring Data repository'leri, JWT güvenliği, `Clock` ve Swagger ayarları, demo verisi |

Bir istek: Controller isteği bir Request record'una çevirir → `mediator.send(request)` → önce
doğrulama (anotasyonlar, sonra Validator) → Handler transaction içinde kuralları uygular → cevap
entity değil view olarak döner. Katman diyagramı, istek akışı, durum makinesi ve paket yapısı:
[`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## Veritabanı Şeması

Veritabanı Supabase'de yönetilen **PostgreSQL 17**; tablolar `leave_mgmt` şemasındadır. Şema
`db/scripts` altındaki SQL scriptleriyle kurulur; uygulama tablo oluşturmaz, açılışta yalnızca entity'lerle
uyumu denetler (`ddl-auto: validate`). Testler aynı scriptlerle açılan geçici bir PostgreSQL kullanır
(Testcontainers).

| Grup | Tablolar |
|---|---|
| Organizasyon | `departments`, `employees` |
| İzin tanımları | `leave_types`, `public_holidays` |
| İzin işlemleri | `leave_requests`, `leave_balances` |
| Kayıt (yalnızca eklenir) | `leave_request_history`, `balance_transactions`, `annual_accrual_runs` |

- 9 tablo; 14 yabancı anahtar, 8 CHECK ve 6 UNIQUE kısıtı, 21 indeks.
- Hiçbir tabloda satır silinmez; çalışan ve izin türü pasife alınır.
- Aynı kayıt aynı anda iki işlemle değişirse iyimser kilit (`@Version`) ikincisini durdurur ve 409 döner.
- Gün sayıları `numeric(4,1)` (yarım gün desteklenir).

ER diyagramı, her kısıtın koruduğu iş kuralı, sorgu incelemesi ve indeks kararları:
[docs/DATABASE_DESIGN.md](docs/DATABASE_DESIGN.md). Scriptlerin sırası ve çalıştırma kaydı:
[db/README.md](db/README.md).

## Kurulum ve Çalıştırma

Ayrıntılı adımlar, profiller, Payara Micro ve sorun giderme: [docs/DEPLOYMENT.md](docs/DEPLOYMENT.md).

**Ön koşullar:** JDK 21 (`JAVA_HOME` JDK 21'i göstermeli), Docker Desktop, Git. Maven gerekmez (`mvnw`).

```bash
git clone https://github.com/software-lecture-labs/employee-vacation-management.git
cd employee-vacation-management
copy .env.example .env          # Git Bash, macOS / Linux: cp .env.example .env
```

`.env`'de doldurulacaklar: Supabase bağlantısı (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`; özel mesajla
alınır), `JWT_SECRET` (en az 32 bayt: `openssl rand -base64 48`), demo için `DEMO_PASSWORD`.

| Yol | Komut | Adres |
|---|---|---|
| Gömülü Tomcat | `mvnw.cmd clean package -DskipTests` → `java -jar target/employee-vacation-management.war --spring.profiles.active=dev` | http://localhost:8080/swagger-ui.html |
| Docker (Supabase) | `docker compose --profile app up -d --build` | http://localhost:8080/swagger-ui.html |
| Docker (internetsiz) | `SPRING_PROFILES_ACTIVE=local` ile `docker compose --profile app --profile local-db up -d --build` | http://localhost:8080/swagger-ui.html |
| Payara Micro (bonus) | `java -jar payara-micro.jar --deploy target/employee-vacation-management.war --port 8081` | http://localhost:8081/employee-vacation-management/swagger-ui.html |

Uygulamanın ayakta olduğu: `GET /actuator/health` → `{"status":"UP"}`. Git Bash'te `mvnw.cmd` yerine `./mvnw` yazılır. Swagger'da `POST /api/auth/login`
ile giriş yapıp cevaptaki `accessToken`'ı **Authorize** düğmesine yapıştırın.

**Kurulum provası (30.11.2026):** Temiz bir klasörde bu adımlarla derleme ve açılış 5 dakikanın altında
tamamlandı (NFR-09). Açılmazsa en sık sebep `.env`'deki eksik bir değerdir; belirtiler ve çözümleri:
[DEPLOYMENT.md, bölüm 4 ve 6](docs/DEPLOYMENT.md#4-sorun-giderme).

## Demo Kullanıcıları

`dev` ve `local` profillerinde uygulama açılırken, **çalışan tablosu boşsa** demo verisi yüklenir
(`DataSeeder`): 3 departman, 2 İK, 2 yönetici, 6 çalışan ve hepsinin bu yılki bakiyeleri. Bütün
kullanıcıların şifresi `.env`'deki `DEMO_PASSWORD` değeridir (grupta değil, özel mesajla paylaşılır);
boşsa demo verisi yüklenmez. Testlerde ve teslim profilinde demo verisi yoktur.

| Ad Soyad | E-posta | Rol | Departman | Yönetici | Yıllık izin (bu yıl) | Neyi gösterir |
|---|---|---|---|---|---|---|
| Zeynep Aydın | `zeynep.aydin@demo.local` | HR | İnsan Kaynakları | — | 20 | İK-1 (demo 7: kendi talebini onaylayamaz) |
| Murat Çelik | `murat.celik@demo.local` | HR | İnsan Kaynakları | — | 14 | İK-2 (İK-1'in talebini onaylar) |
| Ahmet Yılmaz | `ahmet.yilmaz@demo.local` | MANAGER | Yazılım Geliştirme | — | 26 | 15+ yıl kıdem |
| Elif Kaya | `elif.kaya@demo.local` | MANAGER | Satış | — | 20 | |
| Ayşe Demir | `ayse.demir@demo.local` | EMPLOYEE | Yazılım Geliştirme | Ahmet Yılmaz | 14 | 1–5 yıl kıdem |
| Can Öztürk | `can.ozturk@demo.local` | EMPLOYEE | Yazılım Geliştirme | Ahmet Yılmaz | 20 | 6–14 yıl kıdem |
| Ece Arslan | `ece.arslan@demo.local` | EMPLOYEE | Yazılım Geliştirme | Ahmet Yılmaz | 0 | Bu yıl işe girdi |
| Burak Şahin | `burak.sahin@demo.local` | EMPLOYEE | Satış | Elif Kaya | 20 | 18 yaş koruması |
| Selin Koç | `selin.koc@demo.local` | EMPLOYEE | Satış | Elif Kaya | 20 | 50 yaş koruması |
| Deniz Aksoy | `deniz.aksoy@demo.local` | EMPLOYEE | Satış | — | 14 | Yöneticisi yok, talebini İK onaylar (BR-07) |

Herkesin ayrıca 5 günlük mazeret izni bakiyesi vardır. Bakiyeler yıllık hak edişle aynı kuralla
(`LeaveBalanceService.openYearBalances`) açılır; `annual_accrual_runs` tablosuna kayıt yazılmadığı için
bu yıl için T3 yine çalıştırılabilir.

## API Dokümantasyonu

Uygulama çalışırken bütün uçlar, açıklamaları ve örnek istek/cevaplarıyla Swagger UI'dadır:
**http://localhost:8080/swagger-ui.html** (OpenAPI JSON: `/v3/api-docs`).

1. `POST /api/auth/login` ile demo kullanıcılardan biriyle giriş yapın; cevaptaki `accessToken`'ı kopyalayın.
2. Swagger'da sağ üstteki **Authorize** düğmesine token'ı yapıştırın (`Bearer` yazmadan).
3. Örneğin Ayşe olarak `POST /api/leave-requests` ile talep açın, Ahmet olarak
   `GET /api/leave-requests/pending` ve `POST /api/leave-requests/{id}/approve` ile onaylayın.

Bütün hatalar aynı JSON biçiminde döner (`timestamp`, `status`, `code`, `message`, `path`,
`fieldErrors`). Rol–uç tablosu, hata kodları, durum geçişleri ve `curl` ile örnek akış:
[`docs/API_DOCUMENTATION.md`](docs/API_DOCUMENTATION.md).

## Transaction Senaryoları

_Beş transactional işlem (T1–T5) ve rollback testleri._

| # | İşlem | Bir adım hata verirse | Rollback testi |
|---|---|---|---|
| T1 | İzin onayı: durum, geçmiş satırı, bakiye düşümü | Talep PENDING kalır, geçmiş satırı ve bakiye hareketi oluşmaz, bakiye değişmez (örneğin onay anında bakiye yetmezse) | `LeaveDecisionIntegrationTest` (senaryo A ve B), `ConcurrentApprovalIntegrationTest` (senaryo C) |
| T2 | Onaylı iznin iptali (şirket adına iptal veya iptal talebinin kabulü): durum, geçmiş satırı, gün iadesi | İzin APPROVED (veya CANCEL_REQUESTED) kalır, geçmiş satırı ve iade hareketi oluşmaz, gün iade edilmez | `LeaveCancellationIntegrationTest` |
| T3 | Yıllık hak ediş: bütün aktif çalışanlara hak yazılır, çalıştırma kaydedilir | Hiçbir çalışana hak yazılmaz, çalıştırma kaydı oluşmaz; yıl yeniden çalıştırılabilir | `RunAnnualAccrualIntegrationTest` |
| T4 | Çalışan ekleme: çalışan, ilk şifre ve bu yılın bakiyeleri | Çalışan da oluşmaz; e-posta yeniden kullanılabilir | `CreateEmployeeIntegrationTest` |
| T5 | Gece görevi: süresi dolan her iptal talebi sonuçsuz olur, geçmişe yazılır | Bilerek tek transaction değil: her talep kendi transaction'ında (`REQUIRES_NEW`); hata veren talebin durumu ve geçmiş satırı geri alınır, diğer talepler sonuçsuz olur, hatalı talep ertesi gece yeniden denenir | `ExpireCancellationRequestsIntegrationTest` |

## Testleri Çalıştırma

Ön koşul: Java 21 ve çalışan Docker Desktop. `.env` gerekmez; testler Supabase'e değil,
Testcontainers ile açılan geçici bir PostgreSQL 17'ye (aynı `db/scripts`) bağlanır.

```bash
./mvnw verify                                   # bütün testler + kapsam raporu
./mvnw test -Dtest=LeaveCancellationIntegrationTest   # tek sınıf
```

Kapsam raporu: `target/site/jacoco/index.html`. GitHub Actions her PR'da aynı komutu çalıştırır.

| Tür | Örnek |
|---|---|
| Birim (domain, politika, validator) | `LeaveRequestTest`, `ApproverResolverTest`, `SubmitLeaveValidatorTest` |
| Entegrasyon ve rollback (Testcontainers) | `CreateEmployeeIntegrationTest`, `LeaveCancellationIntegrationTest` |
| Uçtan uca API (JWT, 401/403) | `EmployeeControllerIntegrationTest`, `AuthenticationAndAuthorizationIntegrationTest` |
| Mimari ve doküman | `UseCaseStructureTest`, `OpenApiDocumentationTest` |

Her iş kuralının, rol senaryosunun ve demo adımının hangi testle doğrulandığı:
[`docs/TEST_PLAN.md`](docs/TEST_PLAN.md).

## SOLID Uygulaması

| İlke | Projedeki karşılığı | Somut sınıf | Nasıl görülür |
|---|---|---|---|
| **S** Tek sorumluluk | Her use case tek bir işlemi yapar; ortak kurallar kendi sınıflarındadır | `ApproveLeaveHandler` yalnızca onay; kimin karar verebileceği `ApproverResolver`'da (onay, red, iptal ve detay aynı sınıfı kullanır); bakiye `LeaveBalanceService`'te, durum geçmişi `LeaveHistoryService`'te; "son iki İK" kuralı `HrMinimumRule`'da | "Red kuralı değişirse hangi dosya değişir?" → yalnızca `RejectLeaveHandler` / `RejectLeaveValidator` |
| **O** Açık/kapalı | Yeni işlem = yeni dört dosya (Request, Validator, Handler, Response); `SpringMediator` Handler'ları açılışta kendisi bulur | İzin iptali akışı (5 use case) eklenirken `SpringMediator`'a ve mevcut Handler'ların hiçbirine dokunulmadı | `UseCaseStructureTest`; iptal PR'ının (#122) dosya listesi |
| **L** Yerine geçebilme | Bir arayüzün her uygulaması aynı sözleşmeye uyar | `WorkingDayCalculator` → `WeekdayWorkingDayCalculator`; tatilli bir sürüm aynı arayüzü uygular | Soyut `WorkingDayCalculatorContractTest`: her uygulama aynı testlerden geçmek zorunda |
| **I** Arayüz ayrımı | Küçük, tek amaçlı arayüzler | `RequestHandler` ve `RequestValidator` tek metotlu; `AccessTokenIssuer` tek metotlu; Controller'ların tek bağımlılığı `Mediator` | `LeaveRequestController`: 7 uç nokta, tek alan (`mediator`) |
| **D** Bağımlılığın tersine çevrilmesi | Uygulama katmanı ihtiyacı arayüzle tanımlar, uygulaması başka yerde | Handler'lar `CurrentUserProvider` (JWT uygulaması `infrastructure.security`'de; Handler JWT'yi bilmez), `Clock` (`ClockConfig`), `WorkingDayCalculator` ve `EntitlementPolicy` arayüzlerine bağlı | Testlerde sahte `CurrentUserProvider` (`@MockitoBean`) ve sabit `Clock` verilir |

Katmanların ve bağımlılık yönünün ayrıntısı: [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md);
kararların gerekçeleri: [`docs/TECHNICAL_DECISIONS.md`](docs/TECHNICAL_DECISIONS.md).

**Çapraz SOLID turu:** Her modülü başka bir ekip üyesi beş ilkeye göre inceledi; bulgular kişisel
raporlardadır (Onur'un modülü → `docs/reports/zehra.md`, Bilge'nin modülü → `docs/reports/sude.md`).
İncelemeler kodu değiştirmedi; öneriler dosya sahibine iletildi.

## SonarQube Analysis

Statik analiz yerelde, Docker'da çalışan SonarQube Community Build ile yapılır; test kapsamını JaCoCo ölçer.
Analiz her zaman `dev` dalından, teslimden önce son kez `main` dalından alınır.

**İlk kurulum (bir kez)**

1. `.env` dosyasında `SONAR_DB_PASSWORD` değerini doldurun (sadece yerel Sonar veritabanının şifresi).
2. SonarQube'u başlatın; ilk açılış 1–2 dakika sürer:
   ```bash
   docker compose -f docker-compose.sonar.yml up -d
   ```
3. http://localhost:9000 adresine `admin` / `admin` ile girin ve istenen yeni şifreyi belirleyin.
4. **Create Project → Local project**: anahtar `employee-vacation-management`, ana dal `dev`.
5. **My Account → Security → Generate Tokens** ile bir analiz token'ı üretin ve `.env` içindeki `SONAR_TOKEN` satırına yazın. Token repoya girmez.

**Analiz**

```bash
./mvnw clean verify org.sonarsource.scanner.maven:sonar-maven-plugin:sonar -Dsonar.token=<SONAR_TOKEN>
```

`verify` testleri çalıştırır ve `target/site/jacoco/` altına kapsam raporunu yazar (HTML: `target/site/jacoco/index.html`);
ardından analiz SonarQube'a gönderilir. Sunucu adresi ve proje anahtarı `pom.xml`'de tanımlıdır.
Testler Testcontainers kullandığı için Docker'ın açık olması gerekir. SonarQube'u kapatmak için:
`docker compose -f docker-compose.sonar.yml down` (veriler silinmez).

**Quality Gate:** "Sonar way": yeni kodda kapsam en az %80, tekrar en fazla %3, güvenlik sıcak noktalarının
tamamı incelenmiş; ayrıca tüm kodda Reliability, Security ve Maintainability notları A.

**Tarama geçmişi** (her taramada bir satır eklenir; ekran görüntüleri `docs/sonar/` altında)

| Tarih | Dal / commit | Bug | Zafiyet | Kod kokusu | Kapsam | Tekrar | Notlar (R / S / M) | Quality Gate |
|---|---|---|---|---|---|---|---|---|
| 20.11.2026 | `dev` / `12cf0b0` | 2 | 0 | 0 | %89.7 | %0.0 | D / A / A | Passed |
| 30.11.2026 | `dev` / `964846a` | 0 | 0 (+1 kabul) | 0 | %97.4 (yeni kod %98.4) | %0.0 | A / A / A | Passed |

İlk taramada (temel çizgi, 2.258 satır kod) Reliability notu D çıktı. Nedeni
`WeekdayWorkingDayCalculator` içindeki tek satır: `DayOfWeek` karşılaştırması `!=` ile yapılmış
(kural `java:S8696`; Sonar aynı satırı iki kez sayıyor). Enum için `!=` doğrudur, ama
satırın `switch` ile yeniden yazılmasıyla uyarı kapanacak. Ekran görüntüsü:
[`docs/sonar/sonar-2026-11-20.png`](docs/sonar/sonar-2026-11-20.png).

Son taramada (teslim, 6.8k satır kod) Reliability ve Maintainability'de sorun kalmadı; ilk
taramadaki iki uyarı `switch` ile kapandı. Tek uyarı `SecurityConfig`'te CSRF korumasının
kapatılmasıydı (kural `java:S4502`). Gerekçesiyle **kabul edildi**: API durumsuz (STATELESS),
kimlik doğrulama yalnızca `Authorization: Bearer` başlığıyla yapılıyor; çerez veya oturum
kullanılmadığı için CSRF saldırısı uygulanamaz, CSRF açılırsa token'lı POST istekleri 403 alır.
Kabulden sonra açık sorun 0, Quality Gate Passed. Ekran görüntüsü:
[`docs/sonar/sonar-2026-11-30.png`](docs/sonar/sonar-2026-11-30.png).

## Teknik Kararlar

**REST yerine SOAP ya da gRPC kullanılsaydı ne değişirdi?** Yalnızca giriş katmanı. Controller'lar iş
yapmaz; isteği bir Request nesnesine çevirip mediator'a verir. SOAP endpoint'i ya da gRPC servisi de aynı
nesneyi aynı mediator'a verir. Use case'ler, iş kuralları, veritabanı ve transaction'lar değişmez;
`application` ve `domain` paketlerinde HTTP'ye ya da Swagger'a ait hiçbir import yoktur.

| Dönüşüm | Kurulum | 8 temel izin işlemi | Bütün işlemler |
|---|---|---|---|
| SOAP (Spring-WS) | 1–1,5 kişi-gün | 3–4 kişi-gün | 8–12 kişi-gün |
| gRPC (Spring gRPC) | 1,5–2 kişi-gün | 4–5 kişi-gün | 9–13 kişi-gün |

Değişen bileşenler tablosu, katmanlar arası bağımlılık kararı ve 13 karar kaydı (karar, neden, alternatif,
bedeli): [docs/TECHNICAL_DECISIONS.md](docs/TECHNICAL_DECISIONS.md).

## Ekip

| Ad | GitHub | Sorumlu olduğu modül |
|---|---|---|
| Zehra | @Zehranur04 | Bakiye, hak ediş ve geçmiş; veritabanı |
| Sude | @sudedereli | Organizasyon ve iptal akışı |
| Bilge | @bilgeerol | İzin talebi ve onay akışı |
| Onur | @onurky5149 | Kimlik, güvenlik ve dağıtım |

## Team Contributions

_Kişisel raporlardan (`docs/reports/`) her üye için 5–8 maddelik özet; 28 Kasım._

## Ders Kriterleri

_Her ders kriterinin projedeki kanıtına bağlantı; 28 Kasım._
