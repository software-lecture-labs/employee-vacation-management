# Çalışma Raporu: Bilge

- **GitHub:** @bilgeerol
- **Modül:** İzin talebi ve onay akışı (`leave-request`, `leave-approval`)
- **Sorumlu olduğum gereksinimler:** FR-14, FR-16, FR-17, FR-18, FR-19, FR-20, FR-21, FR-22, FR-24 · bonus FR-36, FR-37 · BR-04, BR-05 (Zehra ile), BR-06, BR-07, BR-09 (red), BR-10 (talep açma), BR-14 · NFR-05, NFR-08 · T1
- **Altyapı işleri:** mediator ve doğrulama hattı, IntelliJ dört dosya şablonu, global hata yönetimi, `ApproverResolver`, eşzamanlı onay testi
- **Dokümanlar:** `API_DOCUMENTATION.md`, sunum iskeleti

---

## 18 Kasım 2026 — feat(mediator): use case mediator'ı ve doğrulama hattı (#91)
**İlgili gereksinimler:** NFR-01, NFR-06 (doğrudan bir FR karşılanmadı; bütün use case'ler bu altyapının üzerine yazılacak)
**Use case(ler):** Yok (altyapı). Sınıflar: `Request`, `RequestHandler`, `RequestValidator`, `Mediator`, `SpringMediator`, `ValidationError`, `ValidationException`
**Ne yaptım:**
- `Request<R>`, `RequestHandler<Q, R>`, `RequestValidator<Q>` ve `Mediator` arayüzlerini yazdım; Controller'lar sadece `mediator.send(request)` çağıracak.
- `SpringMediator`: uygulama açılırken bütün Handler ve Validator bean'lerini generic tiplerinden istek tipine göre eşliyor. Aynı isteğe iki Handler varsa uygulama açılmıyor.
- `send()` sırası: önce istek record'undaki Jakarta anotasyonları, sonra `XxxValidator`, hata yoksa Handler. Hata varsa `ValidationException` atılıyor ve Handler hiç çağrılmıyor.
- `ValidationError` (alan adı + Türkçe mesaj) ve `ValidationException` (değiştirilemez hata listesi) eklendi.
**Validator'a koyduğum kurallar:**
- Yok (altyapı). Mediator'un kuralı: anotasyonlar geçmezse `XxxValidator` çalıştırılmıyor.
**Handler'daki kurallar ve transaction:**
- Mediator transaction açmıyor; `@Transactional` Handler'ın `handle()` metodunda kalıyor. Mediator Handler'ı Spring bean'i üzerinden çağırdığı için transaction proxy'si devrede.
- `@Transactional` yüzünden proxy'lenen Handler'ın istek tipi, asıl sınıfa bakılarak (`ClassUtils.getUserClass`) bulunuyor.
**Neden böyle yaptım (tasarım kararları):**
- Doğrulama Controller'da (`@Valid`) değil mediator'da: gece görevi (T5) ve ileride SOAP/gRPC giriş katmanı da aynı doğrulamadan geçiyor.
- Anotasyon hatası varsa Validator çalışmıyor; Validator'lar boş alan kontrolü yapmak zorunda kalmıyor.
- Yeni use case eklemek `SpringMediator`'ı değiştirmiyor; yeni bean'ler açılışta kendiliğinden bulunuyor (Open/Closed).
- Hatalar alan adına göre sıralanıyor; aynı istek her seferinde aynı sırada hata döndürüyor.
**Testler:**
- `SpringMediatorTest.sendsValidRequestToItsHandler` — geçerli istek Handler'a gidiyor
- `SpringMediatorTest.annotationErrorsStopRequestBeforeHandler` — anotasyon hatasında Handler çağrılmıyor
- `SpringMediatorTest.customValidatorIsSkippedWhenAnnotationsFail` — anotasyon hatasında Validator çalışmıyor
- `SpringMediatorTest.customValidatorErrorsStopRequestBeforeHandler` — Validator hatasında Handler çağrılmıyor
- `SpringMediatorTest.annotationErrorsAreSortedByFieldName` — hatalar alan adına göre sıralı
- `SpringMediatorTest.worksWithoutCustomValidator` — Validator olmayan istek de çalışıyor
- `SpringMediatorTest.findsRequestTypeOfProxiedHandler` — proxy'li Handler'ın istek tipi bulunuyor
- `SpringMediatorTest.failsWhenRequestHasNoHandler`, `rejectsTwoHandlersForSameRequest`, `rejectsMissingRequest` — hatalı kurulum ve boş istek
- `ValidationExceptionTest` — 4 birim testi (mesaj, değiştirilemez liste, boş liste, boş alan)
- `EmployeeVacationManagementApplicationTests` — henüz hiç Handler yokken de uygulama açılıyor
**Karşılaştığım sorun ve çözümü:**
- Yok. Proxy'li Handler'ın generic tipinin okunamaması önceden düşünülüp `findsRequestTypeOfProxiedHandler` testiyle kapatıldı.
**Sunumda anlatacağım tek cümle:**
Controller sadece `mediator.send(request)` der; doğrulama ve doğru Handler'ı bulma tek bir sınıfta, yeni bir use case eklemek bu sınıfa hiç dokunmaz.
**Açık kalanlar:**
- `ValidationException`'ın 400 ve `fieldErrors` cevabına çevrilmesi global hata yönetimi PR'ında yapılacak.
- PR, IntelliJ şablonu ve bu rapor eklenmeden birleştirildi; ikisi #92'de tamamlandı.

## 20 Kasım 2026 — chore(mediator): use case için IntelliJ dosya şablonu (#92)
**İlgili gereksinimler:** NFR-01
**Use case(ler):** Yok (geliştirme aracı)
**Ne yaptım:**
- `docs/intellij/use-case/` altına IntelliJ "File and Code Templates" için bir ana şablon (`Request.java.ft`) ve üç child şablon (`Response`, `Validator`, `Handler`) ekledim.
- `README.md` ile şablonun IntelliJ'e nasıl ekleneceğini ve kullanımını yazdım: pakete sağ tık → New → Use Case → sadece use case adı (`SubmitLeave`).
**Validator'a koyduğum kurallar:**
- Yok
**Handler'daki kurallar ve transaction:**
- Yok. Şablondaki Handler `@Transactional` ile geliyor; sadece okuyan use case'lerde `readOnly = true` yapılması README'de yazıyor.
**Neden böyle yaptım (tasarım kararları):**
- `.idea/` repoya girmediği için şablonlar `docs` altında tutuluyor; herkes kendi IntelliJ'ine bir kez ekliyor.
- Ad olarak sadece use case adı yazılıyor, dört dosya aynı paket ve isim düzeniyle oluşuyor; elle oluştururken çıkan isim hataları önleniyor.
**Testler:**
- IntelliJ'de New → Use Case → `Deneme` ile dört dosyanın doğru ad ve paketle oluştuğu elle denendi; deneme dosyaları silindi.
**Karşılaştığım sorun ve çözümü:**
- Velocity, `#end`'den sonraki satır sonunu yuttuğu için `package` ile `import` satırları bitişik çıkıyordu; şablonlarda ilk satırdan sonra iki boş satır bırakılarak düzeltildi.
**Sunumda anlatacağım tek cümle:**
Her use case dört dosya; şablon sayesinde ekipteki herkes bunları aynı düzenle tek adımda oluşturuyor.
**Açık kalanlar:**
- Şablonu ekipteki diğer üç kişinin de IntelliJ'ine eklemesi gerekiyor.

## 20 Kasım 2026 — feat(error-handling): ortak hata yönetimi (#93)
**İlgili gereksinimler:** NFR-05 · FR-16, FR-17, FR-24, NFR-08 için hata kodları hazırlandı (kuralların kendisi kendi PR'larında)
**Use case(ler):** Yok (altyapı). Sınıflar: `ErrorCategory`, `ErrorCode`, `BusinessException`, `NotFoundException`, `ForbiddenActionException`, `InvalidStateTransitionException`, `InsufficientBalanceException`, `ErrorResponse`, `GlobalExceptionHandler`
**Ne yaptım:**
- `ErrorCode`: her alan hatasının sabit kodu, türü (`ErrorCategory`) ve Türkçe varsayılan mesajı; örneğin `INSUFFICIENT_BALANCE`, `LEAVE_REQUEST_NOT_FOUND`, `SELF_APPROVAL_NOT_ALLOWED`.
- `BusinessException` ve plandaki alt sınıfları: `NotFoundException` (404), `ForbiddenActionException` (403), `InvalidStateTransitionException` (409), `InsufficientBalanceException` (422). Alt sınıflar yanlış türde bir kodla oluşturulamıyor.
- `ErrorResponse`: plandaki tek JSON biçimi (`timestamp`, `status`, `code`, `message`, `path`, `fieldErrors`).
- `GlobalExceptionHandler`: `ValidationException` → 400 ve `fieldErrors`; `BusinessException` → türüne göre 404/403/409/422; iyimser kilit çatışması → 409 `CONCURRENT_UPDATE`; beklenmeyen hata → 500 ve genel mesaj. Bozuk JSON ve yanlış HTTP metodu gibi Spring MVC hataları da aynı biçimde dönüyor.
**Validator'a koyduğum kurallar:**
- Yok
**Handler'daki kurallar ve transaction:**
- Alan hataları `RuntimeException`'dan türüyor; Handler'dan çıkınca transaction geri alınıyor. Handler içinde yakalanıp yutulmamaları gerektiği sınıfın açıklamasında yazıyor.
**Neden böyle yaptım (tasarım kararları):**
- Alan katmanı HTTP kodu bilmiyor, sadece hatanın türünü (`ErrorCategory`) biliyor; tür → HTTP kodu eşlemesi tek yerde, `GlobalExceptionHandler`'da. İleride gRPC aynı türleri kendi durum kodlarına çevirebilir.
- Yeni bir iş kuralı için `ErrorCode`'a bir sabit eklemek yetiyor; `GlobalExceptionHandler` değişmiyor (Open/Closed).
- 500'de ayrıntı sadece loga yazılıyor (SLF4J), istemciye stack trace veya sınıf adı gitmiyor (NFR-05).
- Zaman damgası `Clock` bean'inden geliyor; testte sabit saatle doğrulanabiliyor.
- `@PreAuthorize`'dan gelen Spring Security hataları bilerek yakalanmıyor; 401/403'ü Security üretiyor, yoksa 500'e dönüşürlerdi.
**Testler:**
- `BusinessExceptionTest` — varsayılan ve ayrıntılı mesaj, boş kod, her kodun türü ve Türkçe mesajı, alt sınıfların yanlış kodu reddetmesi
- `GlobalExceptionHandlerTest.validationExceptionBecomes400WithFieldErrors` — 400 ve alan hataları
- `GlobalExceptionHandlerTest.businessExceptionStatusFollowsItsCategory` — 404, 403, 409, 422
- `GlobalExceptionHandlerTest.detailedBusinessMessageIsReturned` — "talep 5 gün, kalan 3 gün" mesajı aynen dönüyor
- `GlobalExceptionHandlerTest.optimisticLockConflictBecomes409` — eşzamanlı güncelleme 409
- `GlobalExceptionHandlerTest.unexpectedErrorHidesDetails` — 500'de hata ayrıntısı cevaba girmiyor
- `GlobalExceptionHandlerTest.malformedJsonBecomes400InSameFormat`, `wrongHttpMethodBecomes405InSameFormat` — Spring MVC hataları aynı biçimde
- `GlobalExceptionHandlerTest.timestampComesFromClock` — zaman damgası `Clock`'tan
**Karşılaştığım sorun ve çözümü:**
- Yok
**Sunumda anlatacağım tek cümle:**
Handler sadece "bakiye yetersiz" der, hangi HTTP koduyla ve hangi JSON'la döneceğine tek bir sınıf karar verir; bu yüzden bütün hatalar aynı biçimde döner.
**Açık kalanlar:**
- 401 ve rol kaynaklı 403 cevaplarının da aynı JSON biçiminde dönmesi Onur'un güvenlik ayarında (`AuthenticationEntryPoint`, `AccessDeniedHandler`) yapılmalı; `ErrorResponse` kullanılabilir.
- Swagger'daki hata örnekleri 24 Kasım'da eklenecek.

## 20 Kasım 2026 — feat(leave-request): talep durum geçişleri ve onaylayıcı seçimi (#94)
**İlgili gereksinimler:** BR-07, BR-08, BR-09, FR-24 · FR-18, FR-21, FR-22, FR-23, FR-25, FR-28, FR-29, FR-31 için entity geçişleri (endpoint'leri kendi PR'larında)
**Use case(ler):** Yok (alan katmanı). Sınıflar: `LeaveRequest`, `LeaveRequestStatus`, `ApproverResolver`, `ApprovalRoute`
**Ne yaptım:**
- `LeaveRequest`'e geçiş metotlarını ekledim: `approve`, `reject`, `withdraw`, `requestCancellation`, `withdrawCancellationRequest`, `rejectCancellationRequest`, `approveCancellationRequest`, `cancel`, `expireCancellationRequest`; ayrıca `isOwnedBy`.
- Geçersiz geçişte `InvalidStateTransitionException` (409) atılıyor; mesaj Türkçe durum adını içeriyor: "Talep 'Reddedildi' durumundayken onaylanamaz."
- `LeaveRequestStatus`'a Türkçe ad (`label()`) ve son durum bilgisi (`isFinal()`) eklendi.
- `ApproverResolver`: İK'nın talebini başka bir aktif İK; diğerlerini aktif yöneticisi; yöneticisi yoksa veya pasifse herhangi bir aktif İK onaylıyor (BR-07, plan K-3). `checkCanDecide` kendi talebinde `SELF_APPROVAL_NOT_ALLOWED`, yanlış kişide `ACTION_NOT_ALLOWED` ile 403 atıyor (FR-24).
**Validator'a koyduğum kurallar:**
- Yok. Gerekçe alanlarının dolu olması entity'de de korunuyor (boş gerekçe programlama hatası sayılıyor); kullanıcıya dönen 400 ilgili Validator'larda yazılacak (BR-09).
**Handler'daki kurallar ve transaction:**
- Entity transaction açmıyor; geçişler onay (T1) ve iptal (T2) Handler'larının transaction'ı içinde çağrılacak.
- Tarih kuralları `today` parametresiyle geliyor: başlamış izin iptal edilemiyor (BR-08), bitişi geçmiş talep onaylanamıyor ama reddedilebiliyor (plan K-11), iptal talebi başlangıç gününde sonuçsuz oluyor (BR-18).
**Neden böyle yaptım (tasarım kararları):**
- Durum değişikliği entity'nin kendi metotlarında: hangi Handler çağırırsa çağırsın reddedilmiş talep onaylanamıyor; kural tek yerde.
- Entity'de setter yok; durum ancak geçerli bir geçişle değişiyor.
- `ApproverResolver` veritabanına bakmıyor, sadece talep sahibine ve yöneticisine bakıyor; bu yüzden saf birim testiyle denenebiliyor. Kural her işlemde yeniden hesaplanıyor; talep beklerken yönetici değişirse yeni yönetici karar veriyor.
- Aynı `ApproverResolver` onay, red, iptal talebi kararı ve şirket adına iptal için kullanılacak (BR-15, BR-17); kural kopyalanmıyor.
- `#93`'teki hata sınıflarına bağlı olduğu için PR, #93 birleşene kadar draft kaldı.
**Testler:**
- `LeaveRequestTest` — 25 test: her geçişin başarılı yolu, geçersiz durumdan geçiş (409), bitişi geçmiş talebin onaylanamaması, başlamış iznin iptal edilememesi, iptal talebinin başlangıç gününde sonuçsuz olması, son durumlardan hiçbir geçiş olmaması, her durumun Türkçe adı
- `ApproverResolverTest.employeeWithActiveManagerIsDecidedByThatManagerOnly` — yöneticisi olan çalışanı sadece yöneticisi onaylar, İK onaylayamaz
- `ApproverResolverTest.inactiveManagerCountsAsNoManager` — pasif yönetici varsa talep İK'ya düşer
- `ApproverResolverTest.hrRequestIsDecidedByAnotherHrEvenIfHrHasManager` — İK'nın talebini başka İK onaylar
- `ApproverResolverTest.ownRequestIsForbiddenWithSelfApprovalCode` — kendi talebi 403 `SELF_APPROVAL_NOT_ALLOWED`
- `ApproverResolverTest` diğer 4 test — yöneticisiz çalışan, pasif İK, yanlış onaylayıcı, doğru onaylayıcı
**Karşılaştığım sorun ve çözümü:**
- Bu iş #93'teki hata sınıflarına bağlıydı ve #93 henüz birleşmemişti; branch #93'ün branch'inden açıldı, PR draft olarak bekletildi.
**Sunumda anlatacağım tek cümle:**
Reddedilmiş bir talebi onaylamaya çalışan her kod entity'nin kendisinden 409 alır; kimin onaylayacağı da tek bir sınıfta, `ApproverResolver`'da.
**Açık kalanlar:**
- #93 birleşince branch `dev`'e rebase edilip draft'tan çıkarılacak.
- Durum geçmişini (`leave_request_history`) yazmak Zehra'nın `LeaveHistoryService`'inde; Handler'lar geçişten sonra onu çağıracak.

## 29 Kasım 2026 — feat(leave-request): izin talebi açma (#95, #128)
**İlgili gereksinimler:** FR-14, FR-16, FR-17, BR-04, BR-05 (talepteki kontrol), BR-06, BR-10
**Use case(ler):** `SubmitLeave` — `POST /api/leave-requests`
**Ne yaptım:**
- #95: talep cevaplarının ortak view'ları (`LeaveRequestView`, `LeaveRequestDetailView`, `EmployeeRef`, `LeaveTypeRef`) ve `LeaveRequestMapper`; `SubmitLeaveRequest` ve tarih kurallarını kontrol eden `SubmitLeaveValidator`. Handler o gün yazılamadı, çünkü giriş yapan kullanıcı (`CurrentUserProvider`) ve geçmiş servisi henüz yoktu.
- #128: `SubmitLeaveHandler` ve `LeaveRequestController`. Talep sahibi gövdeden değil token'dan alınıyor; talep `PENDING` açılıyor ve geçmişin ilk satırı aynı transaction'da yazılıyor. Cevap 201, yeni talebin adresi `Location` başlığında.
- `LeaveRequestRepository`'ye iki sorgu: tarih çakışması ve bir türün yıllık iş günü toplamı.
**Validator'a koyduğum kurallar:**
- Bitiş başlangıçtan önce olamaz; başlangıç ve bitiş aynı takvim yılında olmalı (plan K-2); başlangıç bugünden önce olamaz. "Bugün" `Clock`'tan geliyor (BR-06).
- İstek alanlarında: izin türü, başlangıç ve bitiş zorunlu; açıklama en fazla 500 karakter.
**Handler'daki kurallar ve transaction:**
- `@Transactional`; bakiye ve geçmiş servisleri kendi transaction'ını açmıyor, bu transaction'a katılıyor.
- Sırayla: pasif çalışan 422 (BR-10); olmayan tür 404, pasif tür 422; iş günü 0 ya da 30'dan fazla 400 (BR-01, BR-06); aynı tarihlerle kesişen geçerli talep 409 (FR-17); mazeret izninin yıllık sınırı 422 (BR-04); bakiye yetmezse 422 (FR-16, BR-05).
- Bakiye burada düşülmüyor, sadece kontrol ediliyor; düşüm onayda (T1) ve kontrol orada bir kez daha yapılacak.
**Neden böyle yaptım (tasarım kararları):**
- Çakışma ve mazeret sınırı "geçerli" sayılan talepleri sayıyor: bekleyen, onaylı, iptal talebinde ve iptal talebi sonuçsuz kalmış olanlar. Geri çekilmiş, reddedilmiş ve iptal edilmiş talepler o tarihleri boşaltıyor.
- Mazeret sınırı bekleyen talepleri de sayıyor; böylece 3+3 günlük iki bekleyen mazeret talebiyle 5 gün sınırı aşılamıyor. Bakiye kontrolü ise sadece kalan güne bakıyor, ikinci kontrol onayda.
- Bir yeni hata kodu eklendi: `LEAVE_TYPE_INACTIVE` (422); pasif türle talep açılmasının nedeni kullanıcıya açıkça söyleniyor.
**Testler:**
- `SubmitLeaveValidatorTest` — 6 birim testi (geçerli aralık, bugün başlayan talep, ters aralık, yıl aşımı, geçmiş tarih, birden fazla hata)
- `LeaveRequestMapperTest` — özet ve ayrıntı view'ları
- `SubmitLeaveIntegrationTest` — gerçek giriş, JWT ve PostgreSQL ile 12 test: 201 ve geçmişin ilk satırı, `Location` başlığı, sadece hafta sonu 400, 30 iş gününü aşan aralık 400, geçmiş tarih 400, çakışma 409, geri çekilmiş talep aynı tarihleri engellemiyor, bakiye 422, mazeret sınırı 422, hastalık izni bakiye istemiyor, pasif tür 422, olmayan tür 404, token yok 401
**Karşılaştığım sorun ve çözümü:**
- Handler 20 Kasım'da `CurrentUserProvider` ve `LeaveHistoryService`'i beklediği için ikiye bölündü; view'lar ve Validator #95'le önce birleşti, Handler bu iki parça gelince #128'de yazıldı.
- Testleri çalıştırırken 272 test "ApplicationContext" hatasıyla düştü; sebep Docker'ın kapalı olmasıydı (Testcontainers PostgreSQL'i açamadı). Docker açılınca hepsi geçti.
- Ekip test tabanına `leaveType(code)` yardımcı metodunu eklemişti; testimdeki aynı adlı kopya derleme hatası verdi, kopyayı silip ortak metodu kullandım.
**Sunumda anlatacağım tek cümle:**
Talep açılırken veritabanına giden her kural (çakışma, mazeret sınırı, bakiye) Handler'da, tarihe bakan kurallar Validator'da; talep ve geçmişin ilk satırı tek transaction'da yazılır.
**Açık kalanlar:**
- BR-05'in onaydaki ikinci kontrolü `ApproveLeave` PR'ında.
- `REQUIREMENTS.md`'de daha önce birleşen #93 (NFR-05) ve #94 (BR-07) satırları da bu PR'da işaretlendi.

## 29 Kasım 2026 — feat(leave-request): kendi taleplerim ve talep detayı (#129)
**İlgili gereksinimler:** FR-19, NFR-07
**Use case(ler):** `GetMyLeaves` — `GET /api/leave-requests/mine` · `GetLeaveDetail` — `GET /api/leave-requests/{id}`
**Ne yaptım:**
- `GetMyLeaves`: giriş yapan çalışanın talepleri, sayfalı (varsayılan 20, en fazla 100), isteğe bağlı durum filtresi, başlangıç tarihi yeniden eskiye.
- `GetLeaveDetail`: talebin bütün ayrıntıları (onaylayan, red gerekçesi, iptal bilgileri) ve durum geçmişi, eskiden yeniye.
- `LeaveRequestRepository`'ye iki sayfalı sorgu, `LeaveRequestHistoryRepository`'ye talebin geçmişini getiren sorgu.
**Validator'a koyduğum kurallar:**
- Alanlar arası kural yok; sayfa numarası negatif olamaz, sayfa büyüklüğü 1–100 (istek anotasyonları). Talep id'si zorunlu ve pozitif.
**Handler'daki kurallar ve transaction:**
- İkisi de `@Transactional(readOnly = true)`.
- Liste: çalışan id'si istekte değil, token'da; bu yüzden kimse başkasının listesini isteyemiyor.
- Detay: olmayan talep 404; talebi görebilenler sahibi, sahibinin yöneticisi, talebe karar verebilecek kişi (`ApproverResolver`) ve İK. Diğerleri 403 alıyor.
**Neden böyle yaptım (tasarım kararları):**
- Liste sorgularında çalışan ve izin türü `@EntityGraph` ile aynı sorguda geliyor; 20 satırlık sayfada 20 ayrı sorgu (N+1) atılmıyor. Geçmişte de işlemi yapan kişi aynı sorguda geliyor.
- Geçmiş, ortak `LeaveRequestDetailView`'a değil detay cevabına ayrı alan olarak eklendi; böylece talep açma, onay ve iptal cevapları (Sude'nin kodu dahil) değişmedi.
- Detayı görme yetkisi kural kopyalanmadan `ApproverResolver.canDecide` ile kontrol ediliyor; yöneticisi pasif olan çalışanın talebini İK da görebiliyor.
**Testler:**
- `MyLeaveRequestsIntegrationTest` — gerçek giriş ve PostgreSQL ile 8 test: sadece kendi talepleri ve sıralama, sayfalama ve durum filtresi, geçersiz sayfa büyüklüğü ve durum 400, token yok 401, sahibi detayı ve geçmişi görüyor, yönetici ve İK görüyor, başka çalışan 403, olmayan talep 404
**Karşılaştığım sorun ve çözümü:**
- Yok
**Sunumda anlatacağım tek cümle:**
Çalışan id'si istekte değil token'da olduğu için herkes sadece kendi listesini görür; detayı kimin görebileceği tek bir metotta, onay kuralıyla aynı yerden kontrol edilir.
**Açık kalanlar:**
- #128 birleştikten sonra bu PR'ın taban commit'leri kendiliğinden düşecek.

## 29 Kasım 2026 — feat(leave-request): bekleyen talebi geri çekme (#130)
**İlgili gereksinimler:** FR-18, BR-14
**Use case(ler):** `WithdrawLeave` — `POST /api/leave-requests/{id}/withdraw`
**Ne yaptım:**
- Talep sahibinin bekleyen talebini geri çekmesi: durum `WITHDRAWN` oluyor, geçmişe ikinci satır yazılıyor, cevap talebin ayrıntısı.
**Validator'a koyduğum kurallar:**
- Alanlar arası kural yok; talep id'si zorunlu ve pozitif.
**Handler'daki kurallar ve transaction:**
- `@Transactional`; durum değişikliği ve geçmiş satırı aynı transaction'da (BR-16).
- Olmayan talep 404; talep başkasınınsa 403 (yönetici ve İK dahil, BR-14); talep bekleyen değilse 409 (kural `LeaveRequest.withdraw()`'da).
- Bakiye değişmiyor; bekleyen talepten gün düşülmemişti.
**Neden böyle yaptım (tasarım kararları):**
- "Sadece bekleyen talep" kuralı Handler'da tekrar yazılmadı; entity'nin geçiş metodu zaten koruyor. Handler sadece "talep kimin" sorusunu cevaplıyor.
- Geri çekilen talep, çakışma kontrolünde sayılmıyor; aynı tarihlere yeniden talep açılabiliyor (#128'deki test).
**Testler:**
- `WithdrawLeaveIntegrationTest` — 5 test: sahibi geri çekiyor ve geçmiş 2 satır, yönetici başkasının talebini geri çekemiyor (403), ikinci kez geri çekme 409, olmayan talep 404, token yok 401
**Karşılaştığım sorun ve çözümü:**
- Yok
**Sunumda anlatacağım tek cümle:**
Handler sadece "bu talep senin mi" diye bakar; "bekleyen talep mi" kuralını entity'nin kendisi korur.
**Açık kalanlar:**
- Yok

## 29 Kasım 2026 — feat(leave-request): onay bekleyenler listesi (#131)
**İlgili gereksinimler:** FR-20, BR-07; FR-30 ve BR-18'in acil bayrağı kısmı
**Use case(ler):** `GetPendingApprovals` — `GET /api/leave-requests/pending`
**Ne yaptım:**
- Yönetici ve İK için karar bekleyen işlerin sayfalı listesi: bekleyen izin talepleri ve onaylı izinler için açılmış iptal talepleri, başlangıcı en yakın olan üstte.
- Her satırda talebin özeti, türü (`LEAVE_REQUEST` / `CANCELLATION_REQUEST`), iptal gerekçesi ve `urgent` bayrağı var.
- İznine 3 gün veya daha az kalan iptal talebi acil sayılıyor; kuralı küçük bir `CancellationUrgencyPolicy` sınıfına koydum.
**Validator'a koyduğum kurallar:**
- Alanlar arası kural yok; sayfa 0 veya büyük, büyüklük 1–100 arası (istekteki anotasyonlar, NFR-07).
**Handler'daki kurallar ve transaction:**
- `@Transactional(readOnly = true)`; sadece okuma.
- Kim neyi görür, onay kuralıyla aynı (BR-07): yönetici aktif olduğu sürece ekibini; İK yöneticisi olmayan veya yöneticisi pasif çalışanları ve diğer İK'ları görür. Kendi talebi listeye girmez.
- Endpoint'e sadece `MANAGER` ve `HR` girebiliyor; çalışan 403 alıyor.
**Neden böyle yaptım (tasarım kararları):**
- Kuralı Java'da filtrelemek yerine sorguya yazdım; böylece sayfa ve toplam sayı doğru çıkıyor. Sorgu `ApproverResolver`'daki kuralın aynısı.
- Çalışan ve izin türü `@EntityGraph` ile aynı sorguda geliyor (N+1 yok).
- İptal talepleri ayrı bir uçta değil, aynı listede; onaylayıcı tek ekrandan bakıyor.
**Testler:**
- `PendingApprovalsIntegrationTest` — 8 test: yönetici sadece kendi ekibini görüyor, İK yöneticisiz çalışanı ve diğer İK'yı görüyor ama kendini görmüyor, yöneticisi pasif olan ekibin talebi İK'ya düşüyor, geri çekilen talep listeden çıkıyor, iptal talepleri listede ve yakın olan acil, çalışan 403, büyüklük 101 → 400, token yok 401
**Karşılaştığım sorun ve çözümü:**
- Acil bayrağı Onur'un satırıydı (FR-30) ama dev'de yoktu; liste onsuz eksik kalacağı için küçük politika sınıfını ben yazdım ve Onur'a haber verdim. Gece görevi (FR-31) Onur'da.
- Onay ucu henüz olmadığı için testte iptal talebini repository ile doğrudan kaydettim.
**Sunumda anlatacağım tek cümle:**
"Kim onaylar" kuralı tek yerde yazılı; liste aynı kuralı sorguda uygulayarak herkese sadece kendi kararını gösterir.
**Açık kalanlar:**
- FR-30 satırının işaretlenmesi ve gece görevi (FR-31, BR-18'in ikinci yarısı) Onur'da.

## 29 Kasım 2026 — feat(leave-request): izin onayı (T1) ve gerekçeli red (#133)
**İlgili gereksinimler:** FR-21, FR-22, FR-24, BR-05, BR-07, BR-09, BR-16, T1
**Use case(ler):** `ApproveLeave` — `POST /api/leave-requests/{id}/approve`; `RejectLeave` — `POST /api/leave-requests/{id}/reject`
**Ne yaptım:**
- Onay: durum APPROVED, geçmişe satır, günler bakiyeden düşülüyor; cevap talebin ayrıntısı.
- Red: gövdede gerekçe (`{"reason": "..."}`), durum REJECTED, gerekçe talebe ve geçmişe yazılıyor; bakiye değişmiyor.
- İki uca da sadece `MANAGER` ve `HR` girebiliyor; asıl yetki kontrolü Handler'da `ApproverResolver.checkCanDecide` ile.
**Validator'a koyduğum kurallar:**
- Onay: alanlar arası kural yok; id zorunlu ve pozitif.
- Red: talep seçilmiş olmalı ve gerekçe boş olmamalı; sadece boşluktan oluşan gerekçe de boş sayılıyor (BR-09). Uzunluk en fazla 500 (anotasyon).
**Handler'daki kurallar ve transaction:**
- İkisi de `@Transactional`. Olmayan talep 404; kendi talebi 403 `SELF_APPROVAL_NOT_ALLOWED` (FR-24); onaylayıcısı olmadığı talep 403 (BR-07); bekleyen değilse 409 (kural entity'de).
- Onayda sıra: durum → geçmiş → bakiye. Bakiye yetmezse `InsufficientBalanceException` (422) ve önceki iki adım da geri alınıyor (T1, BR-05'in ikinci kontrolü).
- Aynı talebe aynı anda iki onay gelirse talebin `@Version` alanı ikincisini 409 ile durduruyor (NFR-08; eşzamanlı testi ayrı PR'da).
**Neden böyle yaptım (tasarım kararları):**
- Bakiye talep açılırken de kontrol ediliyor ama arada başka bir izin onaylanmış olabilir; bu yüzden onayda tekrar kontrol şart. Kontrolü ayrıca yazmadım, `deduct` zaten yetmezse hata veriyor ve transaction geri alıyor.
- Red gerekçesi kontrolünü Validator'a koydum (gereksinim tablosunda da orada); böylece Handler'a hiç gitmeden 400 dönüyor.
- Sude'nin iptal uçlarındaki `withId` yöntemini red için de kullandım; id yoldan, gerekçe gövdeden geliyor.
**Testler:**
- `LeaveDecisionIntegrationTest` (mediator + PostgreSQL) — 13 test: onay ve bakiye düşümü, hastalık izninde bakiye değişmiyor, yöneticisiz çalışanı İK onaylıyor, kendi talebini onaylayamama, başka yönetici ve aktif yöneticisi olan çalışanda İK onaylayamıyor, ikinci onay 409 ve bakiye bir kez düşüyor, olmayan talep 404, **rollback senaryo A** (bakiye 5, iki 3 günlük talep; ikinci onay geri alınıyor), **rollback senaryo B** (geçmiş yazılamazsa hiçbir şey değişmiyor), gerekçeli red, boş gerekçe, kendi talebini reddedememe, reddedilen talep onaylanamıyor
- `LeaveDecisionEndpointIntegrationTest` (HTTP) — 5 test: onay 200, red 200, gerekçesiz red 400, çalışan rolü 403, token yok 401
**Karşılaştığım sorun ve çözümü:**
- Senaryo B'de `LeaveHistoryService`'i doğrudan spy yapmak `MANDATORY` yüzünden testleri bozuyordu (TEST_PLAN'daki not); bir alt katman olan `LeaveRequestHistoryRepository.saveAndFlush`'ı bozdum.
**Sunumda anlatacağım tek cümle:**
Onayda durum, geçmiş ve bakiye tek transaction'da değişir; bakiye yetmezse üçü birden geri alınır, talep PENDING kalır.
**Açık kalanlar:**
- Eşzamanlı onay testi (NFR-08, senaryo C) #138'de.

## 29 Kasım 2026 — test(leave-request): eşzamanlı onay testi (#138)
**İlgili gereksinimler:** NFR-08; rollback senaryosu C
**Use case(ler):** `ApproveLeave` (kod değişmedi, sadece test)
**Ne yaptım:**
- İki İK'nın aynı talebi aynı anda onayladığı durumu iki thread ile test ettim.
**Validator'a koyduğum kurallar:**
- Yok (sadece test).
**Handler'daki kurallar ve transaction:**
- Kural zaten vardı: `LeaveRequest`'teki `@Version` alanı. İki onay talebi aynı sürümde okursa, önce yazan kazanır; ikincisinin güncellemesi sürüm tutmadığı için `OptimisticLockingFailureException` alır ve transaction'ı tamamen geri alınır. API'de bu 409 `CONCURRENT_UPDATE` (Onur'un `GlobalExceptionHandler`'ı).
**Neden böyle yaptım (tasarım kararları):**
- İki thread'i sadece aynı anda başlatmak yetmiyor; biri bitmeden öbürü başlamazsa test "409 durum geçişi" ile geçer ve kilidi hiç denememiş olur. Bu yüzden `ApproverResolver`'ı spy yaptım: gerçek yetki kontrolünden sonra iki onay bir `CyclicBarrier`'da buluşuyor. Böylece ikisi de talebi aynı sürümde okumuş oluyor ve test her çalıştırmada aynı sonucu veriyor.
- İşlemi yapan kişi her thread için ayrı (`ThreadLocal`); `CurrentUserProvider` sahtesi o thread'in kişisini döndürüyor.
**Testler:**
- `ConcurrentApprovalIntegrationTest` — 1 test: bir onay başarılı, diğeri `OptimisticLockingFailureException`; talep APPROVED, bakiye bir kez düşmüş (3 gün), 1 geçmiş satırı, 1 bakiye hareketi
**Karşılaştığım sorun ve çözümü:**
- İlk düşündüğüm hâlinde iki thread'in sırası şansa bağlıydı; engel (barrier) ile sabitledim.
**Sunumda anlatacağım tek cümle:**
Aynı talebe iki onay aynı anda gelirse `@Version` ikincisini durdurur; bakiye iki kez düşmez.
**Açık kalanlar:**
- Yok

## 29 Kasım 2026 — docs(swagger): izin talebi uçlarına açıklama ve örnekler (#140)
**İlgili gereksinimler:** #59 (Swagger örnekleri); FR-14 – FR-24 uçlarının dokümantasyonu
**Use case(ler):** Kod değişmedi; `LeaveRequestController`'ın 7 ucu belgelendi
**Ne yaptım:**
- `api/docs/LeaveRequestApi`: 7 uç için özet, açıklama, parametre açıklamaları ve her cevap kodu (201/200, 400, 401, 403, 404, 409, 422) için örnek.
- `api/docs/LeaveRequestExamples`: örnek istek ve cevap JSON'ları; hata mesajları kodun döndürdüğü metinlerle aynı.
- `LeaveRequestController` artık `LeaveRequestApi`'yi uyguluyor; Swagger anotasyonları Controller'ı kalabalıklaştırmıyor.
**Validator'a koyduğum kurallar:**
- Yok (sadece dokümantasyon).
**Handler'daki kurallar ve transaction:**
- Yok (davranış değişmedi).
**Neden böyle yaptım (tasarım kararları):**
- Ekibin diğer modülleriyle aynı düzen: anotasyonlar arayüzde, örnekler ayrı sabit sınıfında.
- Onay ucunda 409'un iki sebebi var (talep bekleyen değil, aynı anda iki onay); ikisini de ayrı örnek olarak gösterdim.
**Testler:**
- `OpenApiDocumentationTest`'e 7 uç eklendi: her ucun özeti ve etiketi var, parametreler açıklamalı, başarı örneğinin alanları Response record'uyla birebir aynı, her hata örneği `ErrorResponse` biçiminde; iç içe görünümler (`LeaveRequestView`, `PendingApprovalView`, `HistoryEntryView`) ve istek gövdeleri (`SubmitLeaveRequest`, `RejectLeaveRequest`) de karşılaştırılıyor.
**Karşılaştığım sorun ve çözümü:**
- Örnekleri tekrar etmemek için ortak parçaları `formatted(...)` ile birleştirmek istedim ama anotasyon değerleri derleme zamanında sabit olmalı; örnekleri tam metin olarak yazdım.
**Sunumda anlatacağım tek cümle:**
Swagger'daki her örnek bir testle koddaki alanlara bağlı; kod değişip örnek eskirse build kırılır.
## 29 Kasım 2026 — docs(api): API dokümantasyonu ve README API bölümü (#141)
**İlgili gereksinimler:** #75 (API dokümantasyonu)
**Use case(ler):** Kod değişmedi
**Ne yaptım:**
- `docs/API_DOCUMENTATION.md`: giriş ve token, roller ve "kim onaylar" kuralı, bütün uçların rol tablosu (ekibin uçları dahil), sayfalama, hata biçimi ve HTTP kodları, talebin durum geçişleri, `curl` ile talep açma → onay akışı.
- README'nin "API Dokümantasyonu" bölümünü doldurdum (Swagger adresi, Authorize adımları); "Transaction Senaryoları" tablosuna T1 satırını ekledim.
**Validator'a koyduğum kurallar:**
- Yok
**Handler'daki kurallar ve transaction:**
- Yok
**Neden böyle yaptım (tasarım kararları):**
- Alan alan açıklamalar ve örnekler zaten Swagger'da ve testle koda bağlı; bu dosya onları tekrar etmiyor, "nereden başlarım" sorusunu cevaplıyor. Tekrar eden bilgi eskir.
- Uç tablosunu Controller'lardaki `@PreAuthorize` satırlarından çıkardım; "rol" sütunu ile Handler'daki kayıt bazlı yetkiyi (sahibi, onaylayıcısı) ayrı gösterdim.
**Testler:**
- Yok (dokümantasyon). Adresler ve roller Controller'larla karşılaştırıldı.
**Karşılaştığım sorun ve çözümü:**
- Yok
**Sunumda anlatacağım tek cümle:**
Swagger "bu uç ne alır, ne döner"i, API_DOCUMENTATION.md "kim hangi uca girer ve bir izin baştan sona nasıl yürür"ü anlatır.
**Açık kalanlar:**
- Yok
