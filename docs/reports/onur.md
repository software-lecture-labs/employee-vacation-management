# Çalışma Raporu: Onur

- **GitHub:** @onurkya5149
- **Modül:** Kimlik, güvenlik ve iptal süresi (`auth`, `security`; `leave-cancellation` içinde gece görevi ve acil uyarısı)
- **Sorumlu olduğum gereksinimler:** FR-01, FR-02, FR-03, FR-04, FR-11, FR-30, FR-31 · bonus FR-05 · BR-10, BR-18 · NFR-04 · T5
- **Altyapı işleri:** proje iskeleti, CI, Dockerfile ve compose, Swagger ayarı, `CONTRIBUTING.md` ve şablonlar, tüm endpoint'lerin yetki testleri

---

## 17 Kasım 2026 — chore(skeleton): proje iskeleti, profiller ve Supabase bağlantısı (#2)
**İlgili gereksinimler:** NFR-01, NFR-04, NFR-09 (doğrudan bir FR karşılanmadı; bütün FR'ler bu iskeletin üzerine yazılacak)
**Use case(ler):** Yok (altyapı)
**Ne yaptım:**
- `pom.xml`: Java 21, Spring Boot 4.1.2, `<packaging>war</packaging>`, `finalName` sürümsüz (`employee-vacation-management.war`).
- Maven Wrapper (`mvnw`, `mvnw.cmd`, Maven 3.9.16): herkes aynı Maven sürümüyle derliyor.
- `EmployeeVacationManagementApplication`: `SpringBootServletInitializer`'dan türüyor; JVM saat dilimi `Europe/Istanbul`.
- Katman paketleri: `api`, `application`, `domain`, `infrastructure` (her birinde `package-info.java` ile katmanın kuralı).
- `application.yml`, `application-dev.yml`, `application-local.yml`; test için `application-test.yml`.
- Supabase bağlantısı `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` ortam değişkenlerinden; `.env.example` eklendi, `.env` `.gitignore`'da.
- `ClockConfig` (`Clock` bean'i) ve `OpenApiConfig` (Swagger UI başlığı).
**Validator'a koyduğum kurallar:**
- Yok (kod yok)
**Handler'daki kurallar ve transaction:**
- Yok. `spring.jpa.open-in-view=false` ile transaction ve lazy yükleme Handler içinde biter.
**Neden böyle yaptım (tasarım kararları):**
- İlk günden WAR: aynı dosya `java -jar` ile gömülü Tomcat'te, bonus olarak Payara Micro'da çalışacak; sonradan çevirmek Dockerfile ve kurulum dokümanını değiştirirdi.
- `ddl-auto: validate`: şema SQL scriptleriyle kuruluyor, Hibernate sadece entity'lerin şemayla uyumunu denetliyor.
- Hikari havuzu 5: dört kişi aynı Supabase'e bağlanıyor.
- Tarih tek bir `Clock`'tan geliyor: testlerde "bugün" sabitlenebiliyor.
- Testler Supabase'e bağlanmıyor; Testcontainers ile `postgres:17-alpine` açılıyor (Supabase PostgreSQL 17).
**Testler:**
- `ClockConfigTest.clockUsesIstanbulTimeZone` — `Clock` bean'inin saat dilimi
- `EmployeeVacationManagementApplicationTests.contextLoads` — uygulama bağlamı test veritabanıyla açılıyor
- `EmployeeVacationManagementApplicationTests.clockAndJvmUseIstanbulTimeZone` — `Clock` ve JVM saat dilimi
**Karşılaştığım sorun ve çözümü:**
- Spring Boot 4'te web starter'ı `spring-boot-starter-webmvc` oldu ve Testcontainers 2'de modül adları değişti (`testcontainers-postgresql`, `org.testcontainers.postgresql.PostgreSQLContainer`); bağımlılıklar buna göre yazıldı.
**Sunumda anlatacağım tek cümle:**
Proje ilk günden çalıştırılabilir WAR olarak kuruldu; aynı dosya gömülü Tomcat'te ve Payara'da çalışıyor, bağlantı bilgileri koda değil ortam değişkenlerine bağlı.
**Açık kalanlar:**
- `db/scripts` dosyalarını test veritabanına yükleyen ortak test tabanı (Zehra, 18 Kasım).
- `@EnableScheduling` ve test profilinde kapatılması gece göreviyle (FR-31) gelecek.
- Güvenlik (`SecurityConfig`, JWT) ve Swagger'da "Authorize" kimlik doğrulama PR'ında.

## 17 Kasım 2026 — docs(contributing): katkı kuralları, şablonlar ve gereksinim listesi (#3, dev'e #103 ile)
**İlgili gereksinimler:** Doğrudan bir FR/BR karşılanmadı; bu PR bütün kodların sözlüğünü (`docs/REQUIREMENTS.md`) ve commit/PR kurallarını getiriyor.
**Use case(ler):** Yok (doküman ve ayar dosyaları)
**Ne yaptım:**
- `CONTRIBUTING.md`: altın kurallar, görev yaşam döngüsü, branch adları, commit başlık + açıklama biçimi, PR kuralları, GitHub ayarları ve günlük ritim.
- `.gitmessage`: `git config commit.template .gitmessage` ile açılan commit şablonu; tür ve kapsam listesi yorum satırlarında.
- `.github/pull_request_template.md`: Özet, İlgili iş, Değişiklikler, Nasıl test edildi, Kontrol listesi (REQUIREMENTS ve rapor kutucukları dahil).
- `.github/ISSUE_TEMPLATE/`: `task.md` (görev), `bug.md` (hata), `config.yml` (boş issue kapalı).
- `docs/REQUIREMENTS.md`: 38 FR, 18 BR, 11 NFR ve T1–T5 tek tabloda; hepsi ⬜, PR sütunu boş.
**Validator'a koyduğum kurallar:**
- Yok (kod yok)
**Handler'daki kurallar ve transaction:**
- Yok (kod yok)
**Neden böyle yaptım (tasarım kararları):**
- Gereksinim kodları commit başlığından çıkarılıp `Refs` satırına alındı; başlık kod listesini bilmeyen biri için de anlaşılır olmalı.
- `REQUIREMENTS.md` satırları yalnızca PR birleşince değişiyor; böylece ekip içi Görev Takibi tablosuyla çelişmiyor.
- Boş issue kapatıldı; her iş görev veya hata şablonuyla açılıyor.
**Testler:**
- Yok (sadece doküman). `.gitmessage` bir deneme reposunda denendi: yorum satırları commit'e girmiyor.
**Karşılaştığım sorun ve çözümü:**
- Yok
**Sunumda anlatacağım tek cümle:**
Commit, branch ve PR kurallarımızı `CONTRIBUTING.md`'ye yazdık; her commit'in sonundaki kodların ne olduğu ve hangi PR ile karşılandığı `docs/REQUIREMENTS.md`'den izleniyor.
**Açık kalanlar:**
- README'deki `docs/REQUIREMENTS.md` linki Zehra'nın README iskeleti PR'ında geliyor.
- Branch koruması ve "Rebase and merge" ayarı repo yöneticisinin yetkisinde; rica edilecek.

## 17 Kasım 2026 — ci(ci): GitHub Actions ile derleme ve testler (#4, dev'e #103 ile)
**İlgili gereksinimler:** NFR-03 (testlerin her PR'da koşması), NFR-04 (iş akışı gizli değer kullanmıyor)
**Use case(ler):** Yok (altyapı)
**Ne yaptım:**
- `.github/workflows/build.yml`: `dev` ve `main`'e açılan her PR'da ve bu branch'lere her birleşmede `./mvnw verify` koşuyor.
- Java 21 (Temurin) kuruluyor, Maven bağımlılıkları önbelleğe alınıyor.
- Test başarısız olursa `target/surefire-reports/` indirilebilir dosya olarak saklanıyor; birleşmelerde WAR dosyası 7 gün saklanıyor.
**Validator'a koyduğum kurallar:**
- Yok (kod yok)
**Handler'daki kurallar ve transaction:**
- Yok
**Neden böyle yaptım (tasarım kararları):**
- Testler Testcontainers ile geçici PostgreSQL açtığı için CI'da Supabase şifresine gerek yok; iş akışı hiçbir secret kullanmıyor ve yetkisi `contents: read` ile sınırlı.
- Aynı branch'e art arda push edilirse eski çalışma iptal ediliyor (`concurrency`).
- SonarQube yerelde çalıştığı için CI'da Sonar adımı yok (plan 10.6).
**Testler:**
- İş akışı `actionlint` ile denetlendi; ilk gerçek çalışma bu PR açıldığında GitHub'da görülecek.
**Karşılaştığım sorun ve çözümü:**
- Yok
**Sunumda anlatacağım tek cümle:**
Her PR birleşmeden önce GitHub Actions'ta derleniyor ve bütün testler gerçek bir PostgreSQL'e karşı koşuyor; kırmızı PR birleşmiyor.
**Açık kalanlar:**
- Branch korumasında "CI yeşil" şartının açılması repo yöneticisinin yetkisinde.

## 22 Kasım 2026 — docs(contributing): katkı kuralları ve CI'ı dev'e taşı (#103)
**İlgili gereksinimler:** NFR-01, NFR-03 (kurallar ve CI ilk kez dev'de)
**Use case(ler):** Yok
**Ne yaptım:**
- #3 ve #4'ün 8 commit'ini güncel `dev`'in üzerine taşıdım; içerik değişmedi.
- `CONTRIBUTING.md`: base'i `dev` olmayan PR birleştirilmez; zincirli PR'da önce rebase ve base değişimi.
- `CONTRIBUTING.md` ve PR şablonu: `dev`'e birleşen PR issue'yu kapatmadığı için issue elle kapatılır.
- Bu rapordaki PR numaralarını ve GitHub kullanıcı adını doldurdum.
**Validator'a koyduğum kurallar:**
- Yok (kod yok)
**Handler'daki kurallar ve transaction:**
- Yok
**Neden böyle yaptım (tasarım kararları):**
- #3 ve #4 zincirli açılmıştı ve base'leri `dev`'e çevrilmeden birleştirildi; değişiklikler önceki branch'lerde kaldı, `dev`'e ulaşmadı. Aynı hata tekrarlanmasın diye kural `CONTRIBUTING.md`'ye yazıldı.
**Testler:**
- Yok (sadece doküman ve CI dosyası). CI iş akışı bu PR'da ilk kez gerçek projede çalışıyor.
**Karşılaştığım sorun ve çözümü:**
- Sorun: kurallar, şablonlar ve CI 5 gün boyunca `dev`'de yoktu; ekip PR şablonunu ve `REQUIREMENTS.md`'yi kullanamadı. Çözüm: commit'ler `dev`'in üzerine yeniden uygulandı ve yeni PR ile birleştirildi.
**Sunumda anlatacağım tek cümle:**
Zincirli PR'larda base'in `dev`'e çevrilmesi unutulunca değişiklik ana dala ulaşmadı; bunu fark edip düzelttik ve kuralı CONTRIBUTING'e ekledik.
**Açık kalanlar:**
- Ekip üyeleri birleşmiş gereksinimlerini sonraki PR'larında `REQUIREMENTS.md`'de ✅ yapacak.

## 22 Kasım 2026 — feat(security): JWT ile giriş, roller ve CurrentUserProvider (#104)
**İlgili gereksinimler:** FR-01, FR-02, FR-03, FR-04, FR-11 · BR-10 (giriş tarafı) · NFR-04, NFR-05
**Use case(ler):** `LoginRequest`, `LoginResponse`, `LoginHandler`; `GetMyProfileRequest`, `GetMyProfileResponse`, `GetMyProfileHandler`
**Ne yaptım:**
- `SecurityConfig`: oturumsuz filtre zinciri; `POST /api/auth/login`, Swagger ve `/actuator/health` dışındaki her adres token istiyor. Token doğrulamasını Spring Security'nin OAuth2 Resource Server filtresi yapıyor (HS256).
- `JwtTokenService`: `sub` = çalışan id'si, `role`, `email`, 60 dakika süre. Anahtar `JWT_SECRET` ortam değişkeninden; 32 bayttan kısaysa uygulama açılmıyor (`JwtProperties`).
- `POST /api/auth/login`: doğru bilgiyle 200 + Bearer token; yanlış şifre, kayıtsız e-posta ve pasif çalışan aynı 401 `INVALID_CREDENTIALS`.
- `GET /api/me`: giriş yapan çalışanın profili (`EmployeeView`: rol, departman, yönetici; şifre hash'i yok).
- `CurrentUserProvider` arayüzü (`currentEmployeeId()`, `currentEmployee()`) ve JWT'den okuyan `JwtCurrentUserProvider`.
- 401 (`AUTHENTICATION_REQUIRED`) ve 403 (`ACTION_NOT_ALLOWED`) cevapları diğer hatalarla aynı JSON biçiminde (`RestAuthenticationEntryPoint`, `RestAccessDeniedHandler`).
- İzin türü ekleme/güncelleme ve şirket izin geçmişi `@PreAuthorize("hasRole('HR')")` ile İK'ya kısıtlandı (#25, #52).
- Swagger'da "Authorize" ile Bearer token girişi.
**Validator'a koyduğum kurallar:**
- `LoginRequest`: e-posta zorunlu, geçerli biçim, en fazla 120 karakter; şifre zorunlu, en fazla 72 karakter (BCrypt sınırı). Alanlar arası kural olmadığı için ayrı Validator sınıfı yok.
**Handler'daki kurallar ve transaction:**
- `LoginHandler` (`@Transactional(readOnly = true)`): e-posta büyük/küçük harfe duyarsız aranıyor; kullanıcı yok, şifre yanlış veya pasifse 401. Kayıtsız e-postada da bir BCrypt karşılaştırması yapılıyor; cevap süresinden e-postanın kayıtlı olup olmadığı anlaşılmasın diye.
- `GetMyProfileHandler` (`@Transactional(readOnly = true)`): çalışan `CurrentUserProvider`'dan; departman ve yönetici transaction içinde okunuyor.
**Neden böyle yaptım (tasarım kararları):**
- Elle JWT filtresi yazmak yerine Spring Security'nin kendi Resource Server desteği: imza, süre ve algoritma denetimini kütüphane yapıyor.
- Handler'lar Spring Security'yi bilmiyor; kimlik `CurrentUserProvider`'dan, token `AccessTokenIssuer`'dan geliyor (DIP). Birim testlerinde ikisi de Mockito ile veriliyor.
- Hatalı giriş için yeni bir hata türü (`ErrorCategory.UNAUTHENTICATED` → 401) eklendi; alan katmanı HTTP bilmeden 401 üretebiliyor.
- Token'da sadece id, rol ve e-posta var; güncel bilgi (aktiflik, departman) her istekte veritabanından okunuyor.
**Testler:**
- `JwtPropertiesTest` — kısa/eksik anahtar ve sıfır süre reddediliyor, anahtar `toString`'de görünmüyor
- `JwtTokenServiceTest` — claim'ler, 60 dakika süre, başka anahtarla imzalı ve süresi dolmuş token reddi
- `JwtCurrentUserProviderTest` — token'dan id ve çalışan, kayıt yoksa 404, giriş yoksa hata
- `LoginHandlerTest` — doğru giriş, e-posta boşlukları, yanlış şifre, kayıtsız e-posta, pasif çalışan, şifrenin loga düşmemesi
- `GetMyProfileHandlerTest` — profil, departman ve yönetici
- `AuthenticationAndAuthorizationIntegrationTest` — 13 uçtan uca test: giriş, 401, bozuk token, 403 ve İK'nın aynı adreste başarılı olması
- `GlobalExceptionHandlerTest` — `INVALID_CREDENTIALS` → 401
**Karşılaştığım sorun ve çözümü:**
- `@PreAuthorize`'dan gelen yetki hatası Controller'da oluştuğu için `GlobalExceptionHandler`'a uğruyor. Bilge'nin tasarımında Security hataları bilerek yeniden fırlatılıyor; böylece hata Security filtresine dönüyor ve 403 de aynı JSON biçimiyle `RestAccessDeniedHandler`'dan çıkıyor.
**Sunumda anlatacağım tek cümle:**
Giriş yapan kullanıcı token'la tanınıyor, rolü token'dan okunuyor; Handler'lar ise kimliği sadece `CurrentUserProvider` arayüzünden alıyor, bu yüzden REST yerine gRPC gelse de değişmiyorlar.
**Açık kalanlar:**
- BR-10'un "pasif çalışan talep açamaz" kısmı Bilge'nin `SubmitLeaveHandler`'ında (`currentEmployee().isActive()`).
- Diğer modüllerin uç noktalarının 403 testleri o uç noktalar birleştikçe bu teste eklenecek.
- Şifre değiştirme (FR-05, bonus) 27 Kasım'da.

## 29 Kasım 2026 — feat(leave-cancellation): gece görevi, süresi dolan iptal talepleri (#132)
**İlgili gereksinimler:** FR-31 · BR-18 (sonuçsuz kısmı; acil bayrağı Bilge'nin #131'inde) · BR-16 · T5
**Use case(ler):** `ExpireCancellationRequestsRequest`, `ExpireCancellationRequestsResponse`, `ExpireCancellationRequestsHandler`, `ExpireCancellationRequestsValidator`
**Ne yaptım:**
- `CancellationExpiryJob`: her gece 00:05'te (Europe/Istanbul) `mediator.send(new ExpireCancellationRequestsRequest())` çağırıyor; iş kuralı içermiyor.
- `ExpireCancellationRequestsHandler`: başlangıcı bugün veya daha önce olan iptal taleplerini buluyor, her birini `CancellationRequestExpirer` ile ayrı transaction'da `CANCEL_REQUEST_EXPIRED` yapıyor.
- Geçmişe `historyService.record(talep, CANCEL_REQUESTED, null, null)` yazılıyor; `actor = null` sistem işlemi demek (Zehra'nın #98 kuralı).
- `SchedulingConfig` ve `app.scheduling.enabled`: zamanlayıcı testlerde kapalı, testler görevi mediator'la çağırıyor.
**Validator'a koyduğum kurallar:**
- Yok; isteğin alanı yok ("bugün" `Clock`'tan, işlemi yapan sistem). Validator dört dosya kuralı için var.
**Handler'daki kurallar ve transaction:**
- T5 bilerek tek transaction değil: `CancellationRequestExpirer.expire` `@Transactional(propagation = REQUIRES_NEW)` ve ayrı bir bean; Handler onu proxy üzerinden çağırdığı için her talep gerçekten kendi transaction'ında.
- Bir talep hata verirse sadece onun transaction'ı geri alınıyor (durum değişikliği de, geçmiş satırı da); hata loglanıyor, sıradaki talebe geçiliyor; talep iptal talebinde kalıyor ve ertesi gece yeniden deneniyor.
- Bu arada biri karar verdiyse talep atlanıyor; görev iki kez çalışsa da aynı talep iki kez işlenmiyor.
**Neden böyle yaptım (tasarım kararları):**
- Gece görevinde tek transaction olsaydı, bozuk bir kayıt bütün gecenin işini geri alırdı (plan 8.3, T5).
- `REQUIRES_NEW` aynı sınıftan `this.expire(...)` ile çağrılsaydı proxy devreye girmez, yeni transaction açılmazdı; bu yüzden ayrı bean.
- Görev de bir giriş kapısı gibi sadece mediator'u çağırıyor; Controller'lardaki kural aynen geçerli.
**Testler:**
- `ExpireCancellationRequestsHandlerTest.failureInOneRequestDoesNotStopTheOthers` — 4 talepten biri hata verince diğerleri işleniyor
- `CancellationExpiryJobTest` — mediator çağrısı, cron `0 5 0 * * *` ve saat dilimi
- `ExpireCancellationRequestsIntegrationTest.expiresRequestsWhoseStartDayHasCome` — bugün ve dün başlayan sonuçsuz, yarın başlayan ve onaylı izin değişmiyor
- `...historyIsWrittenAsSystemActionInTheSameTransaction` — geçmiş satırı `actor_id is null`
- `...runningTwiceDoesNothingTheSecondTime`
- `...failureInOneRequestRollsBackOnlyThatRequest` — T5 rollback: ortadaki talebin geçmişi yazılamayınca yalnızca o geri alınıyor
- `...eachRequestCommitsInItsOwnTransaction` — dıştaki transaction geri alınsa da sonuç kalıcı (`REQUIRES_NEW`)
**Karşılaştığım sorun ve çözümü:**
- Geçmiş servisi `MANDATORY` olduğu için testten doğrudan bozulamıyor; Sude'nin T2 testindeki gibi repository'si `@MockitoSpyBean` ile bozuldu.
**Sunumda anlatacağım tek cümle:**
Gece görevi her talebi kendi transaction'ında işliyor; bir talep bozuksa sadece o geri alınıyor, diğerleri sonuçsuz oluyor ve bozuk talep ertesi gece yeniden deneniyor.
**Açık kalanlar:**
- FR-30'un acil bayrağı Bilge'nin #131'iyle geldi; FR-30 ve BR-18 #138'de işaretlendi.

## 29 Kasım 2026 — test(security): bütün endpoint'lerin rol yetkisi (#134)
**İlgili gereksinimler:** FR-03
**Use case(ler):** Yok (test)
**Ne yaptım:**
- `RoleBasedAuthorizationIntegrationTest`: plan 7.2'deki endpoint tablosunun yetki sütunu koda geçirildi; 25 endpoint, her biri için izinli roller.
- Her endpoint için: token'sız istek 401 `AUTHENTICATION_REQUIRED`; rolü yetmeyen her rol 403 `ACTION_NOT_ALLOWED` ve veritabanında kayıt oluşmuyor; rolü yeten her rol rol engeline takılmıyor.
- Toplam 100 parametreli test: 25 (401) + 28 (403) + 47 (izinli).
**Validator'a koyduğum kurallar:**
- Yok
**Handler'daki kurallar ve transaction:**
- Yok. İzinli rolün olmayan id ile 404 almasının nedeni: Handler'lar önce kaydı arıyor, sonra sahiplik/ekip kontrolünü yapıyor.
**Neden böyle yaptım (tasarım kararları):**
- Token'lar giriş yapılmadan `AccessTokenIssuer` ile üretiliyor: 100 test için 100 BCrypt karşılaştırması yapılmıyor, test hızlı.
- Gövdeli isteklerde boş JSON gönderiliyor; doğrulama mediator'da, yani yetkiden sonra çalıştığı için 403 ile 400 karışmıyor.
- Tablo tek yerde: yeni endpoint eklenince bir satır eklemek yeterli.
**Testler:**
- `RoleBasedAuthorizationIntegrationTest.withoutTokenIs401` (25)
- `RoleBasedAuthorizationIntegrationTest.roleWithoutPermissionIs403` (28)
- `RoleBasedAuthorizationIntegrationTest.roleWithPermissionPassesTheRoleCheck` (47)
**Karşılaştığım sorun ve çözümü:**
- Yok
**Sunumda anlatacağım tek cümle:**
Plan tablosundaki her endpoint'in yetkisi tek bir parametreli testte; bir rol kısıtı unutulursa test kırmızı oluyor.
**Açık kalanlar:**
- Bilge'nin `/pending`, `/approve`, `/reject` ve `/withdraw` uç noktaları #138'de eklendi; tablo 30 uç nokta, 120 test.

## 29 Kasım 2026 — build(docker): Docker imajı, compose, sağlık kontrolü ve Swagger açıklaması (#135)
**İlgili gereksinimler:** NFR-09 (kurulum), NFR-04 · Kriter 9 (uygulama sunucusu: gömülü Tomcat, Docker)
**Use case(ler):** Yok (altyapı)
**Ne yaptım:**
- `Dockerfile`: çok aşamalı; Maven + Temurin 21 ile derleme, `eclipse-temurin:21-jre` ile çalıştırma, root olmayan `app` kullanıcısı, `/actuator/health` ile `HEALTHCHECK`.
- `docker-compose.yml`: `app` profili Supabase'e bağlanıyor (`dev`), `local-db` profili `postgres:17-alpine`'ı aynı `db/scripts` dosyalarıyla açıyor (internetsiz çalışma ve sunum yedeği, port 5433).
- `.dockerignore`: `target/`, `.git/`, `.idea/` ve `.env` imaja girmiyor.
- `spring-boot-starter-actuator`: sadece `/actuator/health` dışarı açık, ayrıntı göstermiyor; diğer actuator adresleri token'sız 401.
- `OpenApiConfig.DESCRIPTION`: Swagger'ın ilk ekranında giriş adımları, roller, hata biçimi ve durum kodları.
**Validator'a koyduğum kurallar:**
- Yok
**Handler'daki kurallar ve transaction:**
- Yok
**Neden böyle yaptım (tasarım kararları):**
- İmaj derlemesinde testler atlanıyor: testler Testcontainers ile Docker istiyor, Docker içinde Docker gerekmesin diye; testler zaten CI'da ve `mvnw verify`'da koşuyor.
- Gizli değerler imaja değil, çalışırken `.env`'den ortam değişkeni olarak giriyor (NFR-04).
- Yerel veritabanı dışarıya 5433'ten açılıyor; bilgisayarda kurulu bir PostgreSQL ile çakışmıyor.
- Sağlık adresi ayrıntı göstermiyor: veritabanı adresi gibi bilgiler dışarı sızmıyor.
**Testler:**
- `PublicEndpointsIntegrationTest.healthIsPublicAndReportsUpWithoutDetails`
- `PublicEndpointsIntegrationTest.otherActuatorEndpointsAreNotPublic`
- `PublicEndpointsIntegrationTest.apiDocumentationCarriesGeneralDescriptionAndBearerScheme`
- İmaj ve compose otomatik testte değil; DEPLOYMENT.md'deki adımlarla elle denenir, sonucu PR açıklamasına yazılır.
**Karşılaştığım sorun ve çözümü:**
- Profil dışı bir servise `depends_on` compose'u hata verdirir; `required: false` ile `local-db` yalnızca açıksa bekleniyor.
**Sunumda anlatacağım tek cümle:**
Uygulama aynı WAR dosyasıyla hem `java -jar` ile hem Docker'da çalışıyor; internet yoksa `local-db` profiliyle aynı şemaya sahip yerel veritabanına bağlanıyor.
**Açık kalanlar:**
- Temiz bilgisayarda kurulum provası (NFR-09, Sude) bu dosyalarla yapılacak.

## 29 Kasım 2026 — feat(auth): kendi şifresini değiştirme, bonus (#136)
**İlgili gereksinimler:** FR-05 (bonus) · FR-02 · BR-10
**Use case(ler):** `ChangeMyPasswordRequest`, `ChangeMyPasswordResponse`, `ChangeMyPasswordHandler`, `ChangeMyPasswordValidator`
**Ne yaptım:**
- `PUT /api/me/password`: `{ currentPassword, newPassword }`; başarılıysa 204.
- Yeni şifre BCrypt hash'i olarak saklanıyor; eski şifreyle giriş artık 401.
- Yetki tablosuna (`RoleBasedAuthorizationIntegrationTest`) eklendi: giriş yapmış herkes.
**Validator'a koyduğum kurallar:**
- Request: mevcut şifre zorunlu (en fazla 72); yeni şifre zorunlu, 8–72 karakter (çalışan eklemedeki kuralla aynı).
- `ChangeMyPasswordValidator`: yeni şifre mevcut şifreyle aynı olamaz → 400, alan `newPassword`.
**Handler'daki kurallar ve transaction:**
- `@Transactional`: pasif çalışan 422 `INACTIVE_EMPLOYEE`; mevcut şifre yanlışsa 422 `WRONG_CURRENT_PASSWORD` ve hiçbir şey değişmiyor; doğruysa yeni hash yazılıyor.
**Neden böyle yaptım (tasarım kararları):**
- Mevcut şifre isteniyor: açık unutulmuş bir oturumda başkası şifreyi değiştiremesin.
- Yanlış mevcut şifre 401 değil 422: kullanıcı zaten giriş yapmış, istek geçerli ama kural izin vermiyor (plan 7.2: 400, 422).
- Şifreler `toString`'de gizli; loga düşmüyor.
- Alınmış token'lar süresi dolana kadar geçerli kalıyor (refresh/iptal listesi yok, plan K-8).
**Testler:**
- `ChangeMyPasswordValidatorTest` — aynı şifre, farklı şifre, şifrelerin loga düşmemesi
- `ChangeMyPasswordHandlerTest` — yeni hash, yanlış mevcut şifre 422, pasif çalışan
- `ChangeMyPasswordIntegrationTest` — değiştikten sonra eski şifre 401 / yeni 200, yanlış mevcut şifre 422, aynı/kısa şifre 400, token'sız 401
**Karşılaştığım sorun ve çözümü:**
- Yok
**Sunumda anlatacağım tek cümle:**
Şifre değiştirmek için mevcut şifre de isteniyor; yeni şifre BCrypt ile saklanıyor ve eski şifreyle giriş hemen kapanıyor.
**Açık kalanlar:**
- Yok

## 29 Kasım 2026 — docs(deploy): DEPLOYMENT.md, README bölümü ve Payara Micro denemesi (#137)
**İlgili gereksinimler:** NFR-09, NFR-04 · Kriter 3 (README), Kriter 9 (uygulama sunucusu), hoca bonusu (aynı WAR Payara'da)
**Use case(ler):** Yok (doküman ve dağıtım ayarı)
**Ne yaptım:**
- `docs/DEPLOYMENT.md`: ön koşullar (JDK 21, Docker, `JAVA_HOME`), `.env` değişkenleri, profiller, üç çalıştırma yolu (gömülü Tomcat, Docker Compose, Payara Micro), sorun giderme tablosu, sunum öncesi kontrol listesi.
- README: "Kimlik, güvenlik ve gece görevi" özellik tablosu, "Kurulum ve Çalıştırma" özeti, Transaction tablosunda T5 satırı.
- Payara için WAR'a `WEB-INF/glassfish-web.xml` (`class-loader delegate="false"`) ve `WEB-INF/beans.xml` (`bean-discovery-mode="none"`) eklendi; gömülü Tomcat bunları yok sayıyor.
**Validator'a koyduğum kurallar:**
- Yok
**Handler'daki kurallar ve transaction:**
- Yok
**Neden böyle yaptım (tasarım kararları):**
- README kısa tutuldu, ayrıntı `DEPLOYMENT.md`'de: hoca README'den genel resmi, dokümandan adımları görür.
- Sorun giderme tablosu ekibin kurulumda yaşadığı gerçek hatalardan çıktı (JRE ile Maven, kapalı Docker, Virtual Machine Platform, kısa JWT anahtarı).
- Payara çakışma önlemleri (plan 12.4) WAR'ın içinde; denemeyi yapan kişinin ek ayar yapması gerekmiyor.
**Testler:**
- Doküman. Mevcut testler Payara dosyalarından etkilenmiyor.
**Karşılaştığım sorun ve çözümü:**
- Kurulum sırasında JRE 1.8 nedeniyle "No compiler is provided" ve Docker'da "Virtual Machine Platform" hatası alındı; çözümleri sorun giderme tablosuna yazıldı.
**Sunumda anlatacağım tek cümle:**
Aynı WAR dosyası gömülü Tomcat'te, Docker'da ve (bonus) Payara Micro'da çalışıyor; bütün adımlar ve sık hatalar DEPLOYMENT.md'de.
**Açık kalanlar:**
- Payara denemesinin sonucu `DEPLOYMENT.md`'nin "Sonuç" kısmına yazılacak.
- NFR-04, son Sonar taramasında "hard-coded password" uyarısı olmadığı görülünce işaretlenecek.

## 29 Kasım 2026 — chore: #134–#137'yi dev'e taşı, FR-30 ve BR-18'i işaretle (#138)
**İlgili gereksinimler:** FR-03, FR-05, FR-30, BR-18 · NFR-09
**Use case(ler):** Yok
**Ne yaptım:**
- #134 (yetki testleri), #135 (Docker), #136 (şifre değiştirme) ve #137 (dokümanlar) zincirli açılmıştı ve base'leri `dev`'e çevrilmeden birleşti; 13 commit güncel `dev`'in üzerine alındı, içerik değişmedi.
- Yetki tablosuna Bilge'nin dört yeni uç noktası eklendi: `GET /pending`, `POST /approve`, `POST /reject` (yönetici ve İK), `POST /withdraw` (herkes). Tablo 30 uç nokta, 120 test.
- `REQUIREMENTS.md`: FR-30 (#131) ve BR-18 (#131, #132) ✅; PR numaraları gerçek numaralarla düzeltildi.
- Bu rapordaki PR numaraları düzeltildi (#133 → #134, #134 → #135, #135 → #136, #136 → #137).
**Validator'a koyduğum kurallar:**
- Yok
**Handler'daki kurallar ve transaction:**
- Yok
**Neden böyle yaptım (tasarım kararları):**
- #103'te yaşanan durum tekrarlandı: zincirli PR'larda önce alttaki birleşti, üsttekiler base'leri `dev`'e çevrilmeden birleştirildi. Değişiklikler kaybolmadı ama `dev`'e ulaşmadı; tek PR ile taşındı.
**Testler:**
- `RoleBasedAuthorizationIntegrationTest` (120), taşınan bütün testler aynen.
**Karşılaştığım sorun ve çözümü:**
- Sorun: CONTRIBUTING.md'deki "base'i `dev` olmayan PR birleştirilmez" kuralına rağmen zincirli PR'lar yine önceki branch'lere birleşti. Çözüm: commit'ler `dev`'e yeniden uygulandı; bundan sonra zincirli PR açmak yerine her PR `dev`'e açılıp sırayla birleştirilecek.
**Sunumda anlatacağım tek cümle:**
Zincirli PR'larda base'in `dev`'e çevrilmesi unutulursa değişiklik ana dala ulaşmıyor; bunu iki kez yaşadık ve her seferinde fark edip düzelttik.
**Açık kalanlar:**
- Yok
