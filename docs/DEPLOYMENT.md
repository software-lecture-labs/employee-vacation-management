# Kurulum ve Çalıştırma (DEPLOYMENT)

Uygulama tek bir çalıştırılabilir WAR dosyasıdır (`target/employee-vacation-management.war`) ve üç yolla
çalışır. Üçünde de **aynı dosya** ve **aynı ortam değişkenleri** kullanılır.

| Yol | Ne zaman | Adres |
|---|---|---|
| [A. Gömülü Tomcat](#a-gömülü-tomcat-java--jar) (zorunlu yol) | Geliştirme ve sunum | http://localhost:8080/swagger-ui.html |
| [B. Docker Compose](#b-docker-compose) | Java/Maven kurmadan; internetsiz sunum yedeği | http://localhost:8080/swagger-ui.html |
| [C. Payara Micro](#c-payara-micro-bonus) (bonus) | "Aynı WAR başka bir uygulama sunucusunda" gösterimi | http://localhost:8081/employee-vacation-management/swagger-ui.html |

---

## 1. Ön koşullar

| Araç | Sürüm | Ne için | Kontrol |
|---|---|---|---|
| JDK | 21 (Eclipse Temurin önerilir) | Derleme ve `java -jar` | `java -version` ve `javac -version` → 21 |
| Docker Desktop | Güncel | Testler (Testcontainers), Docker yolu, SonarQube | `docker run --rm hello-world` |
| Git | Güncel | Repoyu almak | `git --version` |

Maven kurmaya gerek yoktur; repodaki Maven Wrapper (`mvnw`, `mvnw.cmd`) doğru sürümü kendisi indirir.

> **Windows:** `JAVA_HOME` JDK 21'i göstermelidir. Bilgisayarda eski bir Java (ör. 1.8 JRE) varsa
> `mvnw.cmd` "No compiler is provided in this environment" hatası verir. Çözüm:
> `setx JAVA_HOME "C:\Program Files\Eclipse Adoptium\jdk-21..."` ve yeni bir komut penceresi.
>
> Docker Desktop "Virtual Machine Platform is not enabled" derse yönetici PowerShell'de
> `wsl --update` çalıştırıp bilgisayarı yeniden başlatın.

## 2. Ortam değişkenleri (`.env`)

Gizli değerler koda ve repoya yazılmaz (NFR-04). Proje kökünde `.env` dosyası oluşturulur; uygulama
(`spring.config.import`) ve Docker Compose bu dosyayı kendiliğinden okur. `.env` `.gitignore`'dadır.

```bash
copy .env.example .env      # Windows (cmd, PowerShell)
cp .env.example .env        # Git Bash, macOS / Linux
```

| Değişken | Zorunlu | Açıklama |
|---|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | `dev` ve varsayılan profilde | Supabase **Session pooler** (port 5432) JDBC adresi, sonunda `sslmode=require`. Değerler veritabanı sorumlusundan özel mesajla alınır. |
| `JWT_SECRET` | Her zaman | Token imzalama anahtarı, **en az 32 bayt**; boş veya kısaysa uygulama açılmaz. Üretmek için: `openssl rand -base64 48` (Git Bash; Windows'ta `"C:\Program Files\Git\usr\bin\openssl.exe" rand -base64 48`). Herkes kendi anahtarını üretebilir; paylaşılmaz. |
| `JWT_EXPIRATION_MINUTES` | Hayır (60) | Token süresi. |
| `DEMO_PASSWORD` | Demo için | `dev` ve `local` profillerinde demo kullanıcılarının şifresi. Boşsa demo verisi yüklenmez. |
| `SPRING_PROFILES_ACTIVE` | Docker'da | `dev` (Supabase) veya `local` (yerel veritabanı). |
| `LOCAL_DB_URL`, `LOCAL_DB_USERNAME`, `LOCAL_DB_PASSWORD` | `local` profilinde | Yerel veritabanı; bilgisayardan `jdbc:postgresql://localhost:5433/vacation`. |

### Profiller

| Profil | Veritabanı | Farkı |
|---|---|---|
| `dev` | Ortak Supabase | Demo verisi (tablolar boşsa), SQL ve transaction logları açık |
| `local` | Docker'daki `local-db` (aynı `db/scripts`) | İnternetsiz çalışma ve sunum yedeği; demo verisi yüklenir |
| `test` | Testcontainers PostgreSQL 17 | Sadece testler; Supabase'e asla bağlanmaz, `.env` gerekmez |
| (varsayılan) | Supabase | Teslim ve Payara; demo verisi yok, loglar INFO |

## 3. Testler

```bash
./mvnw verify        # macOS / Linux / Git Bash
mvnw.cmd verify      # Windows (cmd)
```

Docker Desktop açık olmalıdır. Aynı komut her PR'da GitHub Actions'ta da koşar
(`.github/workflows/build.yml`).

---

## A. Gömülü Tomcat (`java -jar`)

Zorunlu yol: Spring Boot'un çalıştırılabilir WAR'ı içindeki Tomcat 11 ile açılır.

```bash
mvnw.cmd clean package -DskipTests
java -jar target/employee-vacation-management.war --spring.profiles.active=dev
```

- Komut **proje kökünde** çalıştırılır; `.env` oradan okunur.
- Başlangıç logunda `Tomcat started on port 8080` görünür.
- Kontrol: http://localhost:8080/actuator/health → `{"status":"UP"}`
- Swagger: http://localhost:8080/swagger-ui.html → `POST /api/auth/login` (demo kullanıcıları README'de) →
  sağ üstteki **Authorize** düğmesine `accessToken`'ı yapıştırın.
- IntelliJ'de: Run Configuration → **Active profiles:** `dev`; **Working directory:** proje kökü.

## B. Docker Compose

Java ve Maven gerekmez; imaj Docker içinde derlenir (`Dockerfile`: Maven + Temurin 21 ile derleme,
JRE ile çalıştırma, root olmayan kullanıcı, `HEALTHCHECK`).

### Supabase ile

```bash
docker compose --profile app up -d --build
docker compose ps                  # evm-app "healthy" olmalı (ilk açılış ~1 dakika)
docker compose logs -f app         # loglar
```

### İnternetsiz (sunum yedeği): yerel veritabanı

`local-db` servisi PostgreSQL 17'yi açar ve Supabase'de çalıştırılan `db/scripts` dosyalarının
**aynısını** aynı sırayla yükler (yalnızca ilk açılışta). Önce `.env`'de `LOCAL_DB_PASSWORD` doldurulur.

```bash
set SPRING_PROFILES_ACTIVE=local                                   # Windows (cmd)
export SPRING_PROFILES_ACTIVE=local                                # macOS / Linux
docker compose --profile app --profile local-db up -d --build
```

Sunumdan önce imajlar bir kez indirilmiş olmalıdır (`docker compose --profile app --profile local-db pull`
ve bir kez `--build`); böylece internet olmadan da açılır.

### Durdurma ve sıfırlama

```bash
docker compose --profile app --profile local-db down        # durdur (yerel veri kalır)
docker compose --profile app --profile local-db down -v     # yerel veritabanını da sil (scriptler yeniden yüklenir)
```

## C. Payara Micro (bonus)

Hocanın bonusu: **aynı WAR dosyasının** başka bir uygulama sunucusunda çalışması. Payara Micro 7,
Jakarta EE 11 ve dolayısıyla Spring Boot 4'ün istediği Servlet 6.1'i sağlar. Uygulama sunucuya deploy
edilince içindeki gömülü Tomcat kütüphaneleri (`WEB-INF/lib-provided`) yok sayılır; ana sınıf
`SpringBootServletInitializer`'dan türediği için Spring sunucunun içinde açılır.

Çakışma önlemleri WAR'ın içindedir:

- `WEB-INF/glassfish-web.xml` → `<class-loader delegate="false"/>`: önce uygulamanın kendi
  kütüphaneleri (Hibernate, Spring, Jackson) kullanılır, Payara'nın EclipseLink'i değil.
- `WEB-INF/beans.xml` → `bean-discovery-mode="none"`: Payara'nın CDI'ı uygulamayı taramaz.

### Adımlar

1. Payara Micro 7 (Community) JAR dosyasını indirin: https://www.payara.fish/downloads/payara-platform-community-edition/
   (dosyayı proje köküne `payara-micro.jar` adıyla koyun; repoya girmez, `*.jar` `.gitignore`'da).
2. WAR'ı üretin: `mvnw.cmd clean package -DskipTests`
3. Ortam değişkenlerini verin (Payara `.env` dosyasını değil, ortamı okur; uygulama ise proje kökündeki
   `.env`'yi yine okur, bu yüzden komutu proje kökünde çalıştırın).
4. Başlatın (JDK 21 ile):

```bash
java -jar payara-micro.jar --deploy target/employee-vacation-management.war --port 8081
```

5. Kontrol: http://localhost:8081/employee-vacation-management/actuator/health ve
   http://localhost:8081/employee-vacation-management/swagger-ui.html

### Sonuç

> **Denendi mi:** _(tarih, Payara Micro sürümü)_
> **Sonuç:** _(çalıştı / çalışmadı)_
> **Görülenler:** _(başlangıç logundaki ilgili satırlar; çalışmadıysa hata ve olası neden)_

Çalışmazsa hatanın analizi de bonus için anlatılabilir bir sonuçtur (plan 12.4). Sık görülen nedenler:
Payara'nın kendi JPA/Bean Validation sağlayıcısının devreye girmesi (`glassfish-web.xml` WAR'da mı?),
Payara'nın Java 21 dışında bir JDK ile başlatılması, `JWT_SECRET` gibi ortam değişkenlerinin
verilmemesi (uygulama açılmaz, logda nedeni yazar).

---

## 4. Sorun giderme

| Belirti | Neden | Çözüm |
|---|---|---|
| `JWT_SECRET en az 32 bayt olmalı` ile açılmıyor | `.env`'de `JWT_SECRET` boş/kısa veya komut proje kökünde değil | Anahtarı üretin; komutu proje kökünde çalıştırın |
| `No compiler is provided in this environment` | Maven bir JRE ile çalışıyor | `JAVA_HOME` → JDK 21 (bkz. ön koşullar) |
| Testler `Could not find a valid Docker environment` | Docker Desktop kapalı | Docker'ı açın, "Engine running" bekleyin |
| Supabase'e bağlanamıyor | IPv6 doğrudan adres kullanılmış veya `sslmode` eksik | Session pooler (5432) adresi, sonunda `?sslmode=require` |
| `docker compose` "port is already allocated" | 8080 veya 5433 kullanımda | Diğer uygulamayı kapatın ya da `docker-compose.yml`'de dış portu değiştirin |
| Login 401 `INVALID_CREDENTIALS` | Yanlış şifre, pasif kullanıcı ya da demo verisi yüklenmedi | `DEMO_PASSWORD` dolu mu, profil `dev`/`local` mı |
| `UnknownHostException: <pooler-host>` | `DB_URL` hâlâ `.env.example`'daki yer tutucuyla duruyor | Supabase → **Connect** → **Direct** → Type **JDBC**, Method **Session pooler**; host'u adrese yazın |
| `JDBC URL must contain a / at the end of the host or port` | `DB_URL`'de host'tan sonraki `:5432/postgres` eksik | `jdbc:postgresql://<host>:5432/postgres?sslmode=require` |
| `password authentication failed for user "postgres"` | `DB_PASSWORD` veya `DB_USERNAME` yanlış (kullanıcı adı `postgres.<proje-ref>` olmalı) | Değerleri veritabanı sorumlusundan özelden alın; Supabase'de şifreyi sıfırlamayın (herkesin bağlantısı kopar) |
| Uygulama açıldıktan sonra `Commencing graceful shutdown` ile kapanıyor | Git Bash'te kopyalamak için **Ctrl + C**'ye basıldı (uygulamayı durdurur) | Kopyalamak için seçip sağ tık → Copy veya **Ctrl + Insert** |

## 5. Sunum öncesi kontrol listesi (plan 12.5)

- [x] Temiz bir bilgisayarda README adımlarıyla proje 15 dakikada ayakta (NFR-09; bölüm 6)
- [ ] Demo verisi yükleniyor; üç rolle ve iki İK ile giriş yapılabiliyor
- [ ] Swagger tüm adresleri gösteriyor, "Authorize" ile token girilebiliyor
- [ ] `GET /actuator/health` → `UP`
- [ ] T1 rollback demosu en az iki kez prova edildi
- [ ] Supabase'e erişilemezse `local` profiliyle Docker'daki yerel veritabanında çalışıyor (imajlar önceden indirildi)
- [ ] SonarQube panosu ve son tarama ekran görüntüsü hazır
- [ ] Demonun ekran kaydı yedek olarak hazır

## 6. Kurulum provası (NFR-09)

**30 Kasım 2026, Sude.** Windows, Git Bash, JDK 21.0.13, Docker Desktop. Proje, geliştirme klasöründen ayrı bir kopyada
(`~/kurulum-provasi`), `dev` dalının son halinde (`454ba13`) README'deki gömülü Tomcat yoluyla açıldı.

| Adım | Komut | Sonuç | Süre |
|---|---|---|---|
| İndirme | `git clone … kurulum-provasi`, `git switch dev` | Tamam | < 1 dk |
| `.env` | `.env.example` kopyası, değerler özelden | İlk denemede eksik değerler (aşağıda) | — |
| Derleme | `./mvnw clean package -DskipTests` | BUILD SUCCESS | 10 sn |
| Çalıştırma | `java -jar target/employee-vacation-management.war --spring.profiles.active=dev` | Supabase'e bağlandı; tablo boş olduğu için demo verisi yüklendi (3 departman, 10 çalışan, 2026 bakiyeleri) | ~5 sn |
| Kontrol | `GET /actuator/health`, Swagger UI, `POST /api/auth/login` (demo İK) | `UP`, Swagger açık, `accessToken` döndü | 1–2 dk |

**Sonuç:** `.env` değerleri doğruyken indirme, derleme, açılış ve kontrol **5 dakikanın altında**
tamamlanıyor; NFR-09'daki 15 dakika sınırı karşılanıyor.

**Provanın yakaladıkları:** Uygulama üç kez açılmadı; üçünde de sebep koddaki değil `.env`'deki bir
eksikti ve hata mesajı sebebi doğrudan gösterdi: `DB_URL` yer tutucusu (`<pooler-host>`), adreste
eksik `:5432/postgres`, yanlış `DB_PASSWORD`; ayrıca boş `JWT_SECRET` (uygulama bilerek açılmadı,
NFR-04). Hepsi bölüm 4'teki sorun giderme tablosuna eklendi. Testler Supabase'e bağlanmadığı için bu
eksikler test sırasında görünmüyor; ilk kez çalıştıran herkes `.env`'i bölüm 2'deki tabloya göre
kontrol etmeli.
