# Çalışma Raporu: Sude

- **GitHub:** @sudedereli
- **Modül:** Organizasyon ve iptal akışı (`employee`, `department`, `leave-cancellation`)
- **Sorumlu olduğum gereksinimler:** FR-06, FR-07, FR-08, FR-09, FR-10, FR-23, FR-25, FR-28, FR-29 · bonus FR-38 · BR-02, BR-08, BR-09, BR-13, BR-15, BR-17 · NFR-02, NFR-09 · T2, T4
- **Altyapı işleri:** GitHub Projects panosu, etiketler, milestone'lar ve issue'lar; SonarQube kurulumu ve taramalar; DataSeeder; referans use case (ListDepartments)

---

## 18 Kasım 2026 — build(sonar): yerel SonarQube ve JaCoCo kapsam raporunu ekle (#<PR no>)
**İlgili gereksinimler:** NFR-02, NFR-03 (altyapı; notların A olması ve %80 kapsam 25–26 Kasım'da ölçülecek)
**Use case(ler):** Yok (altyapı)
**Ne yaptım:**
- `docker-compose.sonar.yml`: `sonarqube:community` ve ona ait `postgres:17-alpine`, port 9000; veriler volume'larda kalıcı.
- `pom.xml`: `jacoco-maven-plugin` 0.8.14 (`prepare-agent` + `verify` aşamasında `report`), sürümü sabitlenmiş `sonar-maven-plugin` 5.8.0.7211; `sonar.projectKey`, `sonar.projectName`, `sonar.host.url` property olarak.
- `.env.example`: `SONAR_DB_PASSWORD` ve `SONAR_TOKEN` satırları.
- README "SonarQube Analysis": kurulum, analiz komutu, Quality Gate ölçütleri ve tarama geçmişi tablosu.
- Proje yönetimi (kod dışı): GitHub Projects panosu (Yapılacak / Yapılıyor / İncelemede / Bitti), 7 etiket, 8 aşama milestone'u ve plandaki tüm görevler için 81 issue.
**Validator'a koyduğum kurallar:**
- Yok (kod yok)
**Handler'daki kurallar ve transaction:**
- Yok
**Neden böyle yaptım (tasarım kararları):**
- SonarQube'un kendi PostgreSQL'i var: gömülü H2 sadece deneme içindir, sürüm yükseltmede veriler taşınamaz.
- Sonar veritabanı şifresi compose dosyasına yazılmadı, `.env`'den okunuyor; tanımlı değilse compose açık bir hata mesajıyla durur (NFR-04).
- Sonar eklentisinin sürümü sabit: Sonar sürümsüz `sonar:sonar` kısayolunu kaldırdı, sabit sürüm yükseltmeleri bilinçli yapmamızı sağlar.
- JaCoCo raporu `verify` aşamasında üretiliyor; böylece CI'daki `./mvnw verify` de kapsam raporunu çıkarıyor, Sonar ayrı bir adım istemiyor.
**Testler:**
- Yeni test yok; `./mvnw verify` ile JaCoCo raporunun `target/site/jacoco/` altında oluştuğu doğrulanır.
**Karşılaştığım sorun ve çözümü:**
- Bilgisayarımda Docker kurulumu WSL hatası verdi; ayar dosyaları önce hazırlandı, ilk tarama Docker kurulunca yapılacak.
- 20 Kasım: WSL özellikleri açılıp Docker kuruldu ve ilk tarama yapıldı: Security A, Maintainability A, kapsam %89.7, tekrar %0.0, Quality Gate geçti; Reliability D (`WeekdayWorkingDayCalculator`'da tek uyarı, düzeltme Zehra'ya iletildi). Sonuç README tablosunda, ekran görüntüsü `docs/sonar/` altında (#<PR no>).
**Sunumda anlatacağım tek cümle:**
Kod kalitesini ilk günden yerel SonarQube ile ölçtük; her taramanın sonucu README'deki tabloda, kapsamı da JaCoCo her `verify`'da raporluyor.
**Açık kalanlar:**
- İlk tarama (temel çizgi) ve sonucun README tablosuna eklenmesi.

## 20 Kasım 2026 — feat(department): departmanları sayfalı listelemeyi ekle (#<PR no>)
**İlgili gereksinimler:** FR-10 (listeleme; ekleme ve güncelleme ayrı PR'da), NFR-01, NFR-07
**Use case(ler):** `ListDepartments`
**Ne yaptım:**
- `GET /api/departments?page&size`: departmanlar ada göre sıralı, varsayılan 20 kayıtlık sayfalarla döner.
- `ListDepartmentsRequest` (sayfalama sınırları anotasyonla), `ListDepartmentsHandler` (`@Transactional(readOnly = true)`), `DepartmentController`.
- Ortak `DepartmentView` ve `DepartmentMapper`: ekleme ve güncelleme cevapları da aynı görünümü kullanacak.
**Validator'a koyduğum kurallar:**
- Ayrı Validator yok; `page ≥ 0` ve `size` 1–100 kuralları istek record'undaki anotasyonlarla mediator'da denetleniyor (alanlar arası kural yok).
**Handler'daki kurallar ve transaction:**
- Salt okunur transaction; sıralama `name`, ardından `id` (aynı sayfa her istekte aynı sırada gelsin diye).
**Neden böyle yaptım (tasarım kararları):**
- Cevap ayrı bir Response record'u değil, ortak `PageResponse<DepartmentView>`: Zehra'nın geçmiş araması da sayfalı listeyi böyle dönüyor, istemci bütün sayfalı adreslerde aynı JSON'u görüyor.
- Spring'in `Page` nesnesi dışarı verilmiyor; JSON biçimi Spring sürümüne bağlı kalmıyor.
- Controller'da iş kuralı yok: sadece isteği kurup `mediator.send(...)` diyor.
**Testler:**
- `ListDepartmentsHandlerTest` — repository'ye doğru sayfa ve sıralamanın gitmesi, view'a çevirme (Mockito)
- `ListDepartmentsRequestTest` — boş sayfalamada 0. sayfa ve 20 kayıt
- `DepartmentControllerTest` — 200, sorgu parametreleri ve 400 hata biçimi (MockMvc)
- `ListDepartmentsIntegrationTest` — gerçek PostgreSQL ile ada göre sıra, ikinci sayfa ve geçersiz sayfalamada 400
**Karşılaştığım sorun ve çözümü:**
- Güvenlik altyapısı henüz dev'de olmadığı için "giriş yapmış herkes" kontrolü eklenemedi; güvenlik PR'ı birleşince eklenecek.
**Sunumda anlatacağım tek cümle:**
Departman listesi Controller → Mediator → Handler → Repository yolunu en sade haliyle gösteren referans use case'tir; sayfalama ve hata biçimi bütün listelerle aynıdır.
**Açık kalanlar:**
- Kimlik kontrolü (güvenlik PR'ından sonra), Swagger örnekleri (24 Kasım).

## 27 Kasım 2026 — feat(department): departman ekleme ve güncellemeyi ekle (#117)
**İlgili gereksinimler:** FR-10 (tamamlandı: listeleme #101, ekleme ve güncelleme bu PR)
**Use case(ler):** `CreateDepartment`, `UpdateDepartment`
**Ne yaptım:**
- `POST /api/departments` (201 ve `Location` başlığı) ve `PUT /api/departments/{id}`; ikisi de yalnızca İK (`@PreAuthorize("hasRole('HR')")`).
- Her use case dört dosya (Request, Response, Handler, Validator); cevaplar ortak `DepartmentView`'ı kullanıyor.
- `DepartmentRepository`: `existsByNameIgnoreCase`, `existsByNameIgnoreCaseAndIdNot`.
- `DepartmentController` artık listeleme, ekleme ve güncellemeyi birlikte sunuyor.
**Validator'a koyduğum kurallar:**
- Alanlar arası kural yok; ad zorunlu ve en fazla 100 karakter (istek anotasyonları).
**Handler'daki kurallar ve transaction:**
- Ad büyük/küçük harfe bakmadan tekil: çakışırsa 409 `DUPLICATE_VALUE` (veritabanının tekil kısıtına takılıp 500 dönmesin diye önceden kontrol).
- Olmayan departman güncellenirse 404 `DEPARTMENT_NOT_FOUND`; departman kendi adını koruyabilir.
- Baştaki ve sondaki boşluklar atılıyor; her işlem tek transaction.
**Neden böyle yaptım (tasarım kararları):**
- "Finans" ile "finans" iki ayrı departman olmasın diye ad kontrolü harf duyarsız; veritabanı kısıtı harfe duyarlı olduğu için bu kural uygulama katmanında.
- Departman silinmez (çalışanlar ona bağlı), bu yüzden silme uç noktası yok.
- Güncellenecek kaydın id'si yoldan alınır (`withId`); gövdedeki id yok sayılır. İzin türlerindeki yapıyla aynı.
**Testler:**
- `DepartmentUseCasesIntegrationTest` — ekleme, boşluk temizleme, harf duyarsız çakışma, boş ve uzun ad, güncelleme, aynı adı koruma, başka departmanın adı, olmayan departman
- `DepartmentControllerIntegrationTest` — uçtan uca: herkes listeler, token yoksa 401, İK ekler (201) ve günceller (200), çalışan 403, çakışma 409, boş ad 400, olmayan departman 404
**Karşılaştığım sorun ve çözümü:**
- Testte "Bilgi İşlem" ile "bilgi işlem" eşleşmedi: PostgreSQL `upper` Türkçe İ/i harflerini farklı çeviriyor. Testlerde bu harfleri içermeyen adlar kullanıldı; gerçek kullanımda da bu sınır README'de not edilebilir.
**Sunumda anlatacağım tek cümle:**
Departman yönetiminde yetki controller'da, ad tekilliği Handler'da, biçim kuralları istekte; her katman tek bir işi yapıyor.
**Açık kalanlar:**
- Swagger açıklamaları ve örnekleri.

## 27 Kasım 2026 — feat(employee): çalışan listesi ve detayını ekle (#118)
**İlgili gereksinimler:** FR-09, NFR-07
**Use case(ler):** `ListEmployees`, `GetEmployee`
**Ne yaptım:**
- `GET /api/employees?departmentId&active&page&size` ve `GET /api/employees/{id}`; ikisi de yalnızca İK (`EmployeeController` sınıf seviyesinde `@PreAuthorize("hasRole('HR')")`).
- Cevaplarda Onur'un profil için yazdığı ortak `EmployeeView` kullanıldı (departman adı ve yönetici dahil, şifre hash'i yok).
- `EmployeeSpecifications.matching(departmentId, active)`: boş filtreler sorguya girmiyor.
- `EmployeeRepository.findAll(Specification, Pageable)` üzerinde `@EntityGraph(department, manager)`.
**Validator'a koyduğum kurallar:**
- Alanlar arası kural yok; `departmentId` pozitif, `page ≥ 0`, `size` 1–100 (istek anotasyonları).
**Handler'daki kurallar ve transaction:**
- Salt okunur transaction; sıralama soyad, ad, id. Olmayan çalışan 404 `EMPLOYEE_NOT_FOUND`; pasif çalışan da görüntülenebilir.
**Neden böyle yaptım (tasarım kararları):**
- Filtreler Zehra'nın geçmiş aramasıyla aynı yöntemle (Criteria API) yazıldı: `:p is null or ...` biçimli JPQL PostgreSQL'de boş parametre tipi hatası verebiliyor.
- Listede her satırda departman ve yönetici adı göründüğü için ikisi ana sorguya katıldı; aksi halde 20 satırlık sayfada 40'a yakın ek sorgu atılırdı (N+1).
- Yetki sınıf seviyesinde: çalışan yönetimi uç noktalarının hepsi İK'ya ait, yeni eklenecek metotlar da kendiliğinden korunuyor.
**Testler:**
- `EmployeeQueriesIntegrationTest` — sıralama, departman ve aktiflik filtreleri, ikisi birlikte, ikinci sayfa, yönetici adı, geçersiz filtre/sayfa, detay ve 404
- `EmployeeControllerIntegrationTest` — uçtan uca: İK 200, yönetici 403, token yok 401, geçersiz sayfa 400, olmayan çalışan 404, şifre hash'i cevapta yok
**Karşılaştığım sorun ve çözümü:**
- Bu PR #117'nin (departman) üzerine kuruldu: ikisi de REQUIREMENTS.md özetini ve raporu değiştiriyor, ayrı ayrı açılsalar çakışırdı (CONTRIBUTING 5, bağlı PR'lar).
**Sunumda anlatacağım tek cümle:**
İK çalışanları departmana ve aktifliğe göre süzebiliyor; liste tek sorguyla geliyor ve şifre bilgisi hiçbir cevapta yer almıyor.
**Açık kalanlar:**
- Swagger açıklamaları.

## 27 Kasım 2026 — feat(employee): çalışan eklemeyi ve ilk bakiyeleri ekle (#119)
**İlgili gereksinimler:** FR-06, T4 (FR-33 ve BR-03 Zehra'nın servisiyle)
**Use case(ler):** `CreateEmployee`
**Ne yaptım:**
- `POST /api/employees` (yalnızca İK): 201, `Location` başlığı; cevapta çalışan ve açılan bakiyeler, şifre yok.
- `CreateEmployeeHandler` tek `@Transactional` metotta çalışanı kaydediyor ve `LeaveBalanceService.openYearBalances(çalışan, buYıl, ik)` ile bu yılın bakiyelerini açıyor (Zehra'nın notuna uygun: bakiyeler elle açılmıyor).
- İlk şifre BCrypt ile saklanıyor; `CreateEmployeeRequest.toString` şifreyi göstermiyor (loglara düşmesin).
- Tarih kuralları `EmployeeDateRules`'ta; güncelleme de aynısını kullanacak.
**Validator'a koyduğum kurallar:**
- İşe giriş gelecekte olamaz; doğum en az 15 yıl önce; işe giriş doğumdan sonra.
- Anotasyonlar: ad/soyad zorunlu ve en fazla 50, e-posta geçerli, şifre 8–72, rol ve departman zorunlu, yönetici id'si pozitif.
**Handler'daki kurallar ve transaction:**
- E-posta harf duyarsız tekil (409 `DUPLICATE_VALUE`), departman yoksa 404 `DEPARTMENT_NOT_FOUND`, yönetici yoksa 404 `EMPLOYEE_NOT_FOUND`.
- T4: çalışan ve bakiyeler aynı transaction'da; bakiye adımı hata verirse çalışan da oluşmuyor. İşlemi yapan İK bakiye hareketlerinde "kim" olarak yazılıyor.
**Neden böyle yaptım (tasarım kararları):**
- Hak hesabı tek yerde (Zehra'nın `LeaveBalanceService`'i): yıllık izin kıdem ve yaşa göre, mazeret 5 gün, hastalık ve ücretsiz izne bakiye yok; bu yıl giren birinin yıllık izni 0 (satır var, hareket yok). T3 de aynı metodu kullandığı için iki yol aynı sonucu veriyor.
- Rollback testi, Zehra'nın T3 testindeki yöntemle (hak hesabında yapay hata) yazıldı.
**Testler:**
- `CreateEmployeeIntegrationTest` — şifre hash'i, yıllık 14 + mazeret 5, bu yıl girene 0 ve tek hareket, yönetici, harf duyarsız e-posta çakışması, olmayan departman/yönetici, alan hataları, tarih kuralları, **T4 rollback**
- `EmployeeControllerIntegrationTest` — İK 201 ve bakiyeler, yeni çalışan giriş yapabiliyor, yönetici 403, e-posta 409
**Karşılaştığım sorun ve çözümü:**
- Bu PR #118'in üzerine kuruldu (aynı controller, aynı doküman satırları).
**Sunumda anlatacağım tek cümle:**
İK çalışanı eklediğinde ilk bakiyeleri aynı transaction'da açılıyor; bakiye adımında hata olursa çalışan da kaydedilmiyor (T4).
**Açık kalanlar:**
- Swagger açıklamaları.

## 27 Kasım 2026 — feat(employee): çalışan güncelleme ve pasife almayı ekle (#120)
**İlgili gereksinimler:** FR-07, FR-08, BR-13
**Use case(ler):** `UpdateEmployee`, `DeactivateEmployee`
**Ne yaptım:**
- `PUT /api/employees/{id}` ve `POST /api/employees/{id}/deactivate` (yalnızca İK).
- `HrMinimumRule`: BR-13 tek yerde; iki Handler da kullanıyor.
- `ErrorCode.MANAGER_CYCLE` (422): çalışan kendi ekibindeki birine bağlanamaz.
- `EmployeeRepository.countByRoleAndActiveTrue`.
**Validator'a koyduğum kurallar:**
- Ekleme ile aynı tarih kuralları (`EmployeeDateRules`); çalışan kendi yöneticisi olamaz.
**Handler'daki kurallar ve transaction:**
- Güncelleme: çalışan var mı (404), e-posta başka çalışanda mı (409), departman/yönetici var mı (404), yönetici döngüsü (422), son iki aktif İK'dan birinin rolü İK dışına çıkıyor mu (BR-13, 422).
- Pasife alma: son iki aktif İK'dan biri pasife alınamaz (BR-13, 422); zaten pasif çalışan için işlem hata vermeden aynı cevabı döner.
**Neden böyle yaptım (tasarım kararları):**
- Şifre ve aktiflik güncellemede değişmiyor: şifreyi çalışan kendisi değiştirir (FR-05), aktiflik ayrı ve kayıtlı bir işlem (pasife alma).
- Yönetici döngüsü yeni yöneticiden yukarı doğru zincir izlenerek bulunuyor; zincir her zaman döngüsüz kaldığı için izleme sonlanıyor.
- İşe giriş tarihi değişse bile açılmış bakiyeler değiştirilmiyor; yeni hak bir sonraki T3'te hesaplanıyor.
**Testler:**
- `EmployeeChangesIntegrationTest` — bilgileri güncelleme (şifre değişmiyor), aynı e-postayı koruma, başka çalışanın e-postası 409, kendi yöneticisi olamama, döngü 422, BR-13 (2 İK'da 422, 3 İK'da izin), pasife alma, iki kez pasife alma, 404
- `EmployeeControllerIntegrationTest` — İK günceller 200, yönetici 403, pasife alınan çalışan giriş yapamaz (401), son İK pasife alınamaz 422
**Karşılaştığım sorun ve çözümü:**
- Bu PR #119'un üzerine kuruldu (aynı controller ve doküman satırları).
**Sunumda anlatacağım tek cümle:**
Son iki İK'dan biri pasife alınmak ya da rolü değiştirilmek istenirse sistem 422 ile durduruyor; bu kural tek bir sınıfta ve iki işlem de onu kullanıyor.
**Açık kalanlar:**
- Swagger açıklamaları.

## 27 Kasım 2026 — feat(db): demo verisini yükleyen DataSeeder'ı ekle (#121)
**İlgili gereksinimler:** Demo senaryosu (plan 12, 15); NFR-04 (demo şifresi koda yazılmıyor)
**Use case(ler):** Yok (altyapı); bakiyeler `LeaveBalanceService.openYearBalances` ile
**Ne yaptım:**
- `DataSeeder` (`infrastructure/seed`): yalnızca `dev` ve `local` profillerinde, açılışta ve çalışan tablosu boşsa; 3 departman, 2 İK, 2 yönetici, 6 çalışan.
- Kıdem ve yaşlar hak kuralını gösterecek şekilde seçildi (14 / 20 / 26 gün, 18 ve 50 yaş koruması, bu yıl giren); bir çalışanın yöneticisi yok (BR-07).
- Şifre `DEMO_PASSWORD`'den (`app.demo.password`); boşsa veri yüklenmiyor. `.env.example`'a satır eklendi.
- README "Demo Kullanıcıları" tablosu dolduruldu.
**Validator'a koyduğum kurallar:**
- Yok (use case değil).
**Handler'daki kurallar ve transaction:**
- Bütün yükleme tek `TransactionTemplate` içinde: yarıda hata çıkarsa yarım demo verisi kalmaz.
- Zehra'nın notuna uygun: bakiyeler T4 ile aynı metotla açılıyor, `annual_accrual_runs`'a kayıt yazılmıyor (yazılsaydı bu yıl T3 çalışmazdı).
**Neden böyle yaptım (tasarım kararları):**
- "Tablo boşsa" kuralı ortak Supabase'deki elle eklenmiş kayıtları korur (plan 6. ortak veritabanı kuralı).
- Tarihler sabit değil, bu yıla göre hesaplanıyor: demo hangi yıl açılırsa açılsın aynı hakları gösterir.
**Testler:**
- `DataSeederIntegrationTest` — test profilinde bean yok; 2/2/6 kişi ve 20 bakiye; hak kuralları (26, 20, 14, 18 yaş, 50 yaş, 0); demo şifresiyle giriş; yöneticisiz çalışan; tablo doluysa ve ikinci çalıştırmada hiçbir şey yazmıyor; şifre yoksa yüklemiyor
**Karşılaştığım sorun ve çözümü:**
- Demo 5'teki "bakiyesi 3 gün olan çalışan" onay akışıyla (T1) birlikte hazırlanacak; seeder bakiye kullanımı yazmıyor, çünkü kullanım hareketi bir izin talebine bağlı.
**Sunumda anlatacağım tek cümle:**
Uygulama demo profilinde açılınca on kişilik bir şirket hazır geliyor; herkesin izin hakkı kıdem ve yaşa göre gerçek kuralla hesaplanmış oluyor.
**Açık kalanlar:**
- Demo şifresinin ekibe özel mesajla iletilmesi.

## 28 Kasım 2026 — feat(leave-cancellation): iptal akışını ekle (#122)
**İlgili gereksinimler:** FR-23, FR-25, FR-28, FR-29, BR-08, BR-15, BR-17, T2 (BR-09'un iptal kısmı)
**Use case(ler):** `CancelLeave`, `RequestLeaveCancellation`, `ApproveLeaveCancellation`, `RejectLeaveCancellation`, `WithdrawLeaveCancellation`
**Ne yaptım:**
- `LeaveCancellationController` (`/api/leave-requests/{id}/...`): `cancel` (yönetici/İK), `cancel-request`, `cancel-request/approve` ve `/reject` (yönetici/İK), `cancel-request/withdraw`.
- Beş use case, her biri dört dosya; ortak `LeaveRequestFinder` (talep yoksa 404).
- Durum geçişleri Bilge'nin `LeaveRequest` metotlarıyla, geçmiş Zehra'nın `LeaveHistoryService.record`'uyla, iade Zehra'nın `LeaveBalanceService.refund`'uyla.
- README "Transaction Senaryoları" tablosuna T2 ve T4 satırları.
**Validator'a koyduğum kurallar:**
- İptal ve iptal talebinde gerekçe zorunlu, en fazla 500 karakter (BR-09); red açıklaması isteğe bağlı.
**Handler'daki kurallar ve transaction:**
- Kim iptal eder / kim karar verir (BR-15, BR-17): Bilge'nin `ApproverResolver`'ı (yönetici; yöneticisi yoksa İK; İK'nın iznini başka İK). Kendi talebinde karar verilemez (403 `SELF_APPROVAL_NOT_ALLOWED`).
- İptal talebini yalnızca talep sahibi açar ve geri çeker (403 `ACTION_NOT_ALLOWED`).
- Başlamış izin iptal edilemez, iptal talebi açılamaz ve kabul edilemez (BR-08, 409 `INVALID_STATUS_TRANSITION`).
- **T2:** şirket adına iptal ve iptal talebinin kabulünde durum, geçmiş ve gün iadesi tek transaction'da; iade hata verirse izin önceki durumunda kalır, geçmiş ve iade hareketi oluşmaz.
**Neden böyle yaptım (tasarım kararları):**
- Planda `CancellationAuthorizationPolicy` olarak geçen kural ayrı sınıf yapılmadı: Bilge'nin `ApproverResolver`'ı aynı kuralı uyguluyor ve iptal için de kullanılacağını belirtiyor; iki kopya ileride birbirinden ayrılabilirdi. REQUIREMENTS'taki sınıf adı düzeltildi.
- Uç noktalar Bilge'nin talep controller'ından ayrı bir controller'da: aynı dosyada çalışıp çakışma yaşamamak için; adresler planla aynı.
- Günler yalnızca iptal gerçekleşince iade ediliyor (doğrudan iptal ya da kabul); iptal talebi açmak ve reddetmek bakiyeye dokunmuyor (BR-17).
**Testler:**
- `LeaveCancellationIntegrationTest` — yönetici iptali ve iade, İK'nın yöneticili çalışanı iptal edememesi, yöneticisiz çalışan, İK'nın kendi izni, başlamış izin, bekleyen talep, gerekçe, 404; iptal talebi (sahibi, başkası, başlamış izin); kabul ve iade, kendi talebini kabul edememe, red, vazgeçme; **iki T2 rollback testi**
- `LeaveCancellationControllerIntegrationTest` — uçtan uca demo 8 akışı (talep → kabul), doğrudan iptal, çalışan 403, gerekçesiz 400, gövdesiz red, iptal talebi yokken vazgeçme 409, token yok 401
**Karşılaştığım sorun ve çözümü:**
- Onay akışı (FR-21, Bilge) henüz dev'de olmadığı için testlerde onaylı izin, alan modelinin `approve` metodu ve bakiyeden düşülmüş bir satırla hazırlandı.
**Sunumda anlatacağım tek cümle:**
Onaylı bir izin iptal edildiğinde durum, geçmiş ve gün iadesi tek transaction'da; iade adımı hata verirse izin onaylı kalıyor ve hiçbir gün kaybolmuyor (T2).
**Açık kalanlar:**
- Onay bekleyenler listesinde iptal taleplerinin görünmesi (FR-20, Bilge) ve acil bayrağı (FR-30, Onur); Swagger açıklamaları.


## 28 Kasım 2026 — docs(swagger): departman, çalışan ve iptal için Swagger örneklerini ekle
**İlgili gereksinimler:** FR-06 – FR-10, FR-23, FR-25, FR-28, FR-29 (uç noktaların Swagger açıklamaları), NFR-07
**Use case(ler):** yok (yalnızca doküman; davranış değişmedi)
**Ne yaptım:**
- `DepartmentApi`, `EmployeeApi`, `LeaveCancellationApi` arayüzleri: 13 uç noktanın özeti, açıklaması, parametre açıklamaları ve her cevap kodu için örnek (başarı, 400, 401, 403, 404, 409, 422).
- Örnekler `OrganizationExamples` ve `CancellationExamples` sınıflarında; demo verisindeki kişilerle (Ayşe Demir, Yazılım Geliştirme vb.) yazıldı.
- Üç controller bu arayüzleri uyguluyor; controller'larda yalnızca `implements` ve `@Override` değişti.
**Neden böyle yaptım (tasarım kararları):**
- Zehra'nın `LeaveTypeApi` kalıbı izlendi: Swagger açıklamaları arayüzde, Request ve Response record'ları Swagger'a bağımlı değil; controller okunur kalıyor.
- Hata örneklerindeki `code` değerleri uygulamanın gerçekten döndürdüğü kodlar (örn. `MINIMUM_ACTIVE_HR_REQUIRED` 422, `SELF_APPROVAL_NOT_ALLOWED` 403).
- Red gövdesi Swagger'da da isteğe bağlı (`required = false`), çünkü uç nokta gövdesiz isteği kabul ediyor.
- Yoldan gelen id gövde örneklerinde yok; gövdedeki id yok sayılıyor.
**Testler:**
- `OpenApiDocumentationTest` — 13 uç nokta listeye eklendi: özet, etiket, parametre açıklaması ve örneği; başarı örneğinin alanları Response record'uyla birebir; her 4xx örneği `ErrorResponse` alanlarında ve `status` cevap koduyla aynı; iç içe görünümler (`DepartmentView`, `EmployeeView`, `EmployeeRef`, `BalanceView`, `LeaveRequestDetailView`, `PageResponse`); gövde örnekleri Request alanlarıyla aynı; red gövdesinin isteğe bağlı olduğu
**Karşılaştığım sorun ve çözümü:**
- Örnekler elle yazılınca bir Response'a alan eklendiğinde kolayca eskiyebilir; test her örneği record alanlarıyla karşılaştırdığı için örnek güncellenmezse build kırılıyor.
**Sunumda anlatacağım tek cümle:**
Swagger'daki her örnek testle koda bağlı; bir cevaba alan eklenip örnek unutulursa build kırılıyor.
**Açık kalanlar:**
- Onay akışı uç noktaları gelince (Bilge) demo 8'in Swagger'dan uçtan uca denenmesi.

## 28 Kasım 2026 — docs(test-plan): test planını ekle
**İlgili gereksinimler:** NFR-03, NFR-06 (kanıt); bütün BR'ler, rol senaryoları ve demo adımları (kapsama matrisi)
**Use case(ler):** yok (yalnızca doküman)
**Ne yaptım:**
- `docs/TEST_PLAN.md`: test türleri, çalıştırma komutları, test yazma kuralları, senaryo kapsama matrisi (18 iş kuralı, 9 rol senaryosu, 8 demo adımı, 10 kalite gereksinimi), T1–T5 rollback testleri ve rollback senaryoları A–D, demo öncesi elle kontrol listesi.
- README "Testleri Çalıştırma" bölümü: komutlar, test türleri ve TEST_PLAN bağlantısı.
**Neden böyle yaptım (tasarım kararları):**
- Matristeki her test adı depodaki gerçek bir test metodu; plandaki iskelet bu adlarla dolduruldu. Testi henüz olmayan satırlar ⬜, kısmen test edilenler 🟡 ve eksik kısmı "Bekleyen" sütununda; böylece doküman aynı zamanda ekibin kalan test listesi oldu.
- `MANDATORY` servislerin spy yapılamaması notu eklendi (T2 testinde karşılaştığım sorun); Bilge'nin senaryo B testinde aynı hataya düşmemesi için alt katmanı spy yapma yolu önerildi.
**Testler:**
- Gerekmez (doküman). Matristeki sınıf ve metot adları kaynak koddaki adlarla karşılaştırılarak kontrol edildi.
**Karşılaştığım sorun ve çözümü:**
- Talep ve onay akışı henüz `dev`'de olmadığı için demo 2–7'nin çoğu 🟡/⬜; Bilge'nin PR'ları birleştikçe satırlar güncellenecek.
**Sunumda anlatacağım tek cümle:**
Analizdeki her kuralın ve her demo adımının karşısında onu kanıtlayan testin adı yazıyor; rollback'leri varsaymıyor, veritabanındaki satırları sayarak ölçüyoruz.
**Açık kalanlar:**
- Bekleyen satırların Bilge, Onur ve Zehra'nın PR'larıyla ✅ yapılması; son Sonar taramasından sonra kapsam ve not satırlarının güncellenmesi.

## 28 Kasım 2026 — docs(architecture): mimari dokümanını ekle
**İlgili gereksinimler:** NFR-01 (kanıt), NFR-04, NFR-05, NFR-07, NFR-10 (açıklama)
**Use case(ler):** yok (yalnızca doküman)
**Ne yaptım:**
- `docs/ARCHITECTURE.md`: dört katman ve sorumlulukları, katman diyagramı, paket ağacı, use case dörtlüsü (şirket adına iptal örneğiyle), "kural nereye yazılır" tablosu, yeni use case ekleme adımları, bir isteğin yolculuğu (sıra diyagramı), entity'ler, izin talebinin durum diyagramı, politikalar, transaction / hata / güvenlik / zaman, katman kuralları ve bilinen sapmalar, profiller.
- README "Mimari" bölümü: katman tablosu, kısa istek akışı ve ARCHITECTURE bağlantısı.
**Neden böyle yaptım (tasarım kararları):**
- Kararların gerekçeleri TECHNICAL_DECISIONS.md'de olduğu için tekrar yazılmadı; ilgili karar numarasına (K1–K13) bağlantı verildi. Bu doküman "nasıl", oradaki "neden".
- Diyagramlar Mermaid ile yazıldı: GitHub'da resim olarak görünüyor ve kodla birlikte güncellenebiliyor.
- Katman kuralına uymayan üç yer gizlenmedi, "bilinen sapmalar" tablosunda gerekçesiyle yazıldı (repository'lerin alan katmanından kullanılması, güvenlik hatalarının `ErrorResponse`'u kullanması, geçmiş filtresinin enum'u doğrudan alması).
**Testler:**
- Gerekmez (doküman). Sınıf, paket ve hata kodu adları kaynak koddakilerle karşılaştırıldı; katmanlar arası importlar sayılarak bağımlılık yönü kontrol edildi.
**Karşılaştığım sorun ve çözümü:**
- İlk sürümde (#126) istek akışı diyagramı GitHub'da "Parse error" verdi: mesajdaki `@PreAuthorize` ve `;` işaretlerini Mermaid komut sanıyor. Diyagram düz metinle yeniden yazıldı; Mermaid'de mesajlara `@`, `;` ve `#` yazılmamalı.
- Kodun bağımlılık yönü tam "temiz mimari" değil (alan katmanı Spring Data'ya bağlı). Bunu doküman ile TECHNICAL_DECISIONS §2 arasında tutarlı anlattım: bilinçli bir karar, bedeli ve etkilediği sınıflar yazılı.
**Sunumda anlatacağım tek cümle:**
Controller yalnızca çeviri yapar, her işlem dört dosyalık bir use case'tir ve mediator'dan geçer; protokol değişse yalnızca giriş katmanı yeniden yazılır.
**Açık kalanlar:**
- Talep/onay use case'leri ve gece görevi gelince sayıların ve diyagramdaki örneklerin güncellenmesi.

## 30 Kasım 2026 — docs(sonar): teslim öncesi son tarama, test planı ve gereksinimler
**İlgili gereksinimler:** NFR-01, NFR-02, NFR-03, NFR-06, NFR-07, NFR-10
**Use case(ler):** yok (tarama ve doküman)
**Ne yaptım:**
- `dev` (`964846a`) üzerinde son SonarQube taraması: Quality Gate Passed, kapsam %97.4 (yeni kod %98.4), tekrar %0.0, Reliability ve Maintainability 0 sorun. Sonuç README tablosuna ve `docs/sonar/sonar-2026-11-30.png`'ye eklendi.
- Tek uyarı (CSRF korumasının kapatılması, `java:S4502`) Sonar'da gerekçesiyle kabul edildi; gerekçe README'de.
- TEST_PLAN: Bilge ve Onur'un testleri matrise işlendi (BR-03/04/05/06/07/09/10/14/16/18, demo 2–8, T1, T5, senaryo A–C); durum özeti teslim günü için güncellendi.
- ARCHITECTURE: gece görevi (`infrastructure.scheduler`) diyagrama ve paket ağacına eklendi; sayılar güncellendi.
- REQUIREMENTS: NFR-01, 02, 03, 06, 07, 10 ✅; FR-10 satırındaki fazla sütun düzeltildi.
- `.gitignore`: `.sonar/` ve `.scannerwork/`.
**Neden böyle yaptım (tasarım kararları):**
- CSRF'i açmak yerine uyarıyı kabul ettim: API çerez kullanmıyor, kimlik `Authorization` başlığıyla geliyor; CSRF açılsa token'lı POST istekleri 403 alırdı. Kod değiştirmek yerine kararı görünür kılmak doğru yoldu.
**Testler:**
- `./mvnw clean verify` ve Sonar analizi BUILD SUCCESS.
**Karşılaştığım sorun ve çözümü:**
- Quality Gate ilk analizde "1 condition failed" (yeni kodda 1 sorun = CSRF) verdi; gerekçeli kabulden sonra Passed oldu.
- SonarQube girişinde e-posta değil `admin` kullanıcı adı kullanılıyor.
**Sunumda anlatacağım tek cümle:**
Teslimde Quality Gate yeşil, kapsam %97 ve açık sorun yok; tek uyarıyı kapatmak yerine neden güvenli olduğunu yazarak kabul ettik.
**Açık kalanlar:**
- NFR-09 temiz kurulum provası; BR-02/FR-38 resmi tatiller (bonus) uygulanmadı.

## 30 Kasım 2026 — docs(deploy): temiz kurulum provası
**İlgili gereksinimler:** NFR-09
**Use case(ler):** yok (prova ve doküman)
**Ne yaptım:**
- Projenin ayrı bir kopyasında (`~/kurulum-provasi`, `dev` / `454ba13`) README'deki gömülü Tomcat yolunu baştan sona uyguladım: derleme 10 saniye, açılış birkaç saniye; `/actuator/health` `UP`, Swagger açık, demo İK ile giriş 200.
- Sonuçları `DEPLOYMENT.md` bölüm 6'ya, yakalanan hataları bölüm 4'teki sorun giderme tablosuna, kısa özeti README'ye yazdım; NFR-09 ✅.
**Neden böyle yaptım (tasarım kararları):**
- Provayı geliştirdiğim klasörde değil ayrı bir kopyada yaptım ki derlenmiş dosyalar ve önbellekler sonucu etkilemesin.
- Hataları "bizde oldu, düzelttik" diye geçmek yerine belirti → neden → çözüm biçiminde dokümana ekledim; ilk kez kuran herkes aynı mesajları görecek.
**Testler:**
- Elle prova: health, Swagger, `POST /api/auth/login`.
**Karşılaştığım sorun ve çözümü:**
- Uygulama üç kez açılmadı, üçünde de sebep `.env`'di: `DB_URL` yer tutucusu (`<pooler-host>`), adreste eksik `:5432/postgres`, yanlış `DB_PASSWORD`; ardından boş `JWT_SECRET`. Testler Testcontainers kullandığı için bunlar haftalardır fark edilmemişti. Değerleri Zehra'dan özelden alıp, `JWT_SECRET`'ı `openssl rand -base64 48` ile üreterek çözdüm.
- Git Bash'te kopyalamak için Ctrl + C'ye basınca uygulama kapandı; dokümana not ettim.
- Ortak Supabase veritabanı boştu, demo verisi prova sırasında yüklendi; ekibe haber verdim.
**Sunumda anlatacağım tek cümle:**
Kurulum provası 5 dakikanın altında bitti; asıl kazancı, ilk kez kuran birinin karşılaşacağı üç `.env` hatasını bizden önce yakalaması oldu.
**Açık kalanlar:**
- Yok (bonus resmi tatiller uygulanmadı).

## 1 Aralık 2026 — docs(readme): SOLID bölümü ve SOLID turu (Bilge'nin modülü)
**İlgili gereksinimler:** Ders kriteri 4 (SOLID), NFR-01
**Use case(ler):** yok (doküman ve kod incelemesi)
**Ne yaptım:**
- README'deki boş "SOLID Uygulaması" bölümünü doldurdum: beş ilke için projedeki karşılık, somut sınıf ve nasıl görüleceği (test veya PR).
- Planın SOLID turu gereği Bilge'nin modülünü inceledim: `SubmitLeaveHandler`, `ApproveLeaveHandler`, `RejectLeaveHandler`, `WithdrawLeaveHandler`, `GetPendingApprovalsHandler`, `GetMyLeavesHandler`, `GetLeaveDetailHandler`, `LeaveRequestController`, `CancellationUrgencyPolicy`, `LeaveRequestRepository`. Bilge'nin dosyalarında değişiklik yapmadım.

**SOLID turu (Bilge'nin modülü):**

| İlke | Sonuç | Örnek |
|---|---|---|
| S | Uygun | Onay, red, geri çekme ayrı Handler'lar; karar yetkisi `ApproverResolver`'da, bakiye `LeaveBalanceService`'te, acil kuralı `CancellationUrgencyPolicy`'de |
| O | Uygun | Yedi use case eklenirken `SpringMediator`'a ve başka modüllerin Handler'larına dokunulmadı |
| L | Uygun | `SubmitLeaveHandler` `WorkingDayCalculator` arayüzünü kullanıyor; sözleşme testinden geçen her uygulama yerine konabilir |
| I | Uygun | `LeaveRequestController`'ın tek bağımlılığı `Mediator`; Handler'lar yalnızca ihtiyaç duydukları servisleri alıyor (`WithdrawLeaveHandler` 3 bağımlılık) |
| D | Uygun | Handler'lar `CurrentUserProvider` ve `Clock`'a bağlı; "bugün" ve "isteği yapan kim" testte sabitlenebiliyor |

Beş ilkede de engelleyici bir sorun yok. Dört küçük öneri çıktı (karar Bilge'de):
1. **Tekrar eden arama:** Onay, red, geri çekme ve detay Handler'ları talebi `findById(...).orElseThrow(LEAVE_REQUEST_NOT_FOUND)` ile ayrı ayrı arıyor. İptal modülündeki `LeaveRequestFinder` ortak bir pakete taşınıp dördünde kullanılabilir.
2. **"Gün tutan durumlar":** `SubmitLeaveHandler.ACTIVE_STATUSES` (PENDING, APPROVED, CANCEL_REQUESTED, CANCEL_REQUEST_EXPIRED) bir alan bilgisi. `LeaveRequestStatus`'a bir metot (`holdsDays()` gibi) olarak taşınırsa yeni bir durum eklendiğinde tek yer değişir (O).
3. **Onaylayıcı kuralı iki yerde:** BR-07 hem `ApproverResolver`'da (Java) hem `findDecidableBy` sorgusunda (JPQL) var. Sayfalamanın doğru çalışması için bilinçli bir seçim ve `PendingApprovalsIntegrationTest` iki tarafı birlikte doğruluyor; kural değişirse ikisinin birlikte değişmesi gerektiği iki sınıfın açıklamasında da yazılabilir.
4. **`SubmitLeaveHandler`'ın boyu:** Yıllık sınır (BR-04) ve 30 iş günü (BR-06) kontrolleri Handler'ın içinde. `HrMinimumRule` gibi ayrı bir kural sınıfına (`AnnualLeaveLimitRule`) alınırsa Handler yalnızca akışı anlatır; şimdiki hali de okunur ve testli.

Bu notları Bilge'ye mesajla ilettim.

**Neden böyle yaptım (tasarım kararları):**
- SOLID tablosunu README'de proje geneli için, modül incelemesini kişisel raporda tuttum; Zehra'nın Onur'un modülü için kullandığı biçimin aynısı.
- Başka birinin koduna dokunmadım; bulgular dosya sahibinde karar verilecek öneriler olarak yazıldı.
**Testler:**
- Kod ve test değişikliği yok. README'deki sınıf adları kaynak koddakilerle karşılaştırıldı.
**Karşılaştığım sorun ve çözümü:**
- Yok.
**Sunumda anlatacağım tek cümle:**
Her SOLID ilkesinin projede açılıp gösterilebilecek bir sınıfı var; Liskov'u ise sözleşme testi kanıtlıyor: iş günü hesaplayan her sınıf aynı testlerden geçmek zorunda.
**Açık kalanlar:**
- Yok.
