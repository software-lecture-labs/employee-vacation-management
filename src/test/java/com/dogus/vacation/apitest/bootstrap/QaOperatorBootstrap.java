package com.dogus.vacation.apitest.bootstrap;

import java.io.IOException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Optional;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.TypeExcludeFilter;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.classreading.MetadataReader;
import org.springframework.core.type.classreading.MetadataReaderFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.dogus.vacation.EmployeeVacationManagementApplication;
import com.dogus.vacation.domain.model.Department;
import com.dogus.vacation.domain.model.Employee;
import com.dogus.vacation.domain.model.enums.Role;
import com.dogus.vacation.domain.service.LeaveBalanceService;
import com.dogus.vacation.infrastructure.persistence.DepartmentRepository;
import com.dogus.vacation.infrastructure.persistence.EmployeeRepository;

/**
 * İlk QA İK (test operatörü) hesabını bir kez oluşturan, tekrar çalıştırılabilir kurulum aracı.
 *
 * <p><b>Neden var:</b> çalışan ekleme ve bütün İK işlemleri İK token'ı ister; uygulamada kayıt (self-registration)
 * uç noktası yoktur. Mevcut bir İK hesabına erişim olmadığında ilk İK hesabı API ile açılamaz. Bu araç
 * projenin kendi {@code DataSeeder} desenini izler: aynı {@link PasswordEncoder} (BCrypt) ve aynı
 * {@link LeaveBalanceService#openYearBalances} yolu. Sonraki bütün QA hesapları ve test verisi bu operatörle
 * gerçek API üzerinden oluşturulur.
 *
 * <p><b>Güvenlik sınırları:</b>
 * <ul>
 *   <li>Yalnızca test kaynaklarındadır; uygulama paketine (WAR) girmez, otomatik çalışmaz.</li>
 *   <li>Yalnızca {@code @qa-test.local} e-postası kabul eder; şifre {@code .env}'deki {@code QA_OPERATOR_PASSWORD}.</li>
 *   <li>E-posta zaten kayıtlıysa <b>hiçbir şeyi değiştirmez</b> (şifre, rol, aktiflik dahil) ve çıkar.</li>
 *   <li>Mevcut hiçbir kaydı güncellemez veya silmez; yalnızca yeni QA çalışanı, ilk bakiyeleri ve gerekirse
 *       "QA Otomasyon Departmanı" oluşturur. Hepsi tek transaction'dadır.</li>
 *   <li>Web sunucusu, gece görevi ve demo verisi yükleyicisi ({@code dev}/{@code local} profili) çalışmaz;
 *       bu profillerle başlatılırsa reddeder. Test sınıfları (ör. Testcontainers yapılandırması) taranmaz.</li>
 *   <li>Şifreyi hiçbir yere yazmaz.</li>
 * </ul>
 *
 * <pre>
 * ./mvnw spring-boot:test-run "-Dspring-boot.run.main-class=com.dogus.vacation.apitest.bootstrap.QaOperatorBootstrap"
 * </pre>
 */
public final class QaOperatorBootstrap {

    static final String QA_DOMAIN = "@qa-test.local";
    static final String QA_DEPARTMENT = "QA Otomasyon Departmanı";
    static final String DEFAULT_EMAIL = "qa.operator" + QA_DOMAIN;

    private QaOperatorBootstrap() {
    }

    public static void main(String[] args) {
        int exitCode;
        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(EmployeeVacationManagementApplication.class)
                .web(WebApplicationType.NONE)
                .properties("app.scheduling.enabled=false", "spring.main.banner-mode=off")
                .initializers(ctx -> ctx.getBeanFactory().registerSingleton("qaExcludeTestClasses", new ExcludeTestClasses()))
                .run(args)) {
            exitCode = run(context);
        }
        System.exit(exitCode);
    }

    private static int run(ConfigurableApplicationContext context) {
        Environment env = context.getEnvironment();
        if (Arrays.stream(env.getActiveProfiles()).anyMatch(p -> p.equals("dev") || p.equals("local") || p.equals("test"))) {
            System.out.println("QA-BOOTSTRAP RED: profilsiz çalıştırılmalı (aktif: " + Arrays.toString(env.getActiveProfiles()) + ").");
            return 2;
        }
        String email = Optional.ofNullable(env.getProperty("QA_OPERATOR_EMAIL")).filter(s -> !s.isBlank()).orElse(DEFAULT_EMAIL);
        String password = env.getProperty("QA_OPERATOR_PASSWORD");
        if (!email.toLowerCase().endsWith(QA_DOMAIN)) {
            System.out.println("QA-BOOTSTRAP RED: e-posta QA alan adında değil.");
            return 2;
        }
        if (password == null || password.length() < 8 || password.length() > 72) {
            System.out.println("QA-BOOTSTRAP RED: QA_OPERATOR_PASSWORD tanımlı değil veya 8–72 karakter değil.");
            return 2;
        }

        EmployeeRepository employees = context.getBean(EmployeeRepository.class);
        DepartmentRepository departments = context.getBean(DepartmentRepository.class);
        PasswordEncoder encoder = context.getBean(PasswordEncoder.class);
        LeaveBalanceService balances = context.getBean(LeaveBalanceService.class);
        Clock clock = context.getBean(Clock.class);
        TransactionTemplate tx = new TransactionTemplate(context.getBean(PlatformTransactionManager.class));

        String result = tx.execute(status -> {
            if (employees.findByEmailIgnoreCase(email).isPresent()) {
                return "MEVCUT — " + email + " zaten kayıtlı; hiçbir şey değiştirilmedi.";
            }
            Department department = departments.findAll().stream()
                    .filter(d -> QA_DEPARTMENT.equals(d.getName()))
                    .findFirst()
                    .orElseGet(() -> departments.save(new Department(QA_DEPARTMENT)));
            LocalDate today = LocalDate.now(clock);
            Employee operator = new Employee("QA", "Otomasyon Operatörü", email,
                    today.minusYears(5).withDayOfYear(15), LocalDate.of(1990, 4, 12), Role.HR, department);
            operator.setPasswordHash(encoder.encode(password));
            Employee saved = employees.save(operator);
            int opened = balances.openYearBalances(saved, today.getYear(), saved).size();
            return "OLUŞTURULDU — çalışan #" + saved.getId() + " (" + email + ", HR), departman #" + department.getId()
                    + ", " + opened + " bakiye açıldı.";
        });
        System.out.println("QA-BOOTSTRAP " + result);
        return 0;
    }

    /**
     * Test sınıflarını ({@code target/test-classes}) bileşen taramasından çıkarır: Testcontainers yapılandırması
     * gibi test bean'leri bu araçta yüklenmez; yalnızca uygulamanın kendi bean'leri kullanılır.
     */
    static final class ExcludeTestClasses extends TypeExcludeFilter {
        @Override
        public boolean match(MetadataReader reader, MetadataReaderFactory factory) throws IOException {
            return reader.getResource().getURL().toString().replace('\\', '/').contains("/test-classes/");
        }
    }
}
