package com.pki.ca;

import com.pki.ca.entity.Role;
import com.pki.ca.entity.User;
import com.pki.ca.enums.RoleName;
import com.pki.ca.enums.UserStatus;
import com.pki.ca.repository.RoleRepository;
import com.pki.ca.repository.UserRepository;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@org.springframework.test.context.ActiveProfiles("test")
public class MySqlMigrationAndPersistenceIntegrationTest {

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        MySqlSupport.configure(registry,"pki_clean");
    }

    @Test
    void upgradeFromPhaseFour() throws Exception {
        String url = MySqlSupport.url("pki_upgrade");
        var old = Flyway.configure().dataSource(url,"pki_test",MySqlSupport.password()).target("4").load();
        assertThat(old.migrate().migrationsExecuted).isEqualTo(4);
        var phaseFive=Flyway.configure().dataSource(url,"pki_test",MySqlSupport.password()).target("7").load();
        assertThat(phaseFive.migrate().migrationsExecuted).isEqualTo(3);
        phaseFive.validate();
        var current = Flyway.configure().dataSource(url,"pki_test",MySqlSupport.password()).load();
        assertThat(Flyway.configure().dataSource(url,"pki_test",MySqlSupport.password()).target("8").load()
                .migrate().migrationsExecuted).isEqualTo(1);
        assertThat(current.migrate().migrationsExecuted).isEqualTo(flyway.info().applied().length-8);
        current.validate();
        assertThat(current.migrate().migrationsExecuted).isZero();
        try (var c = java.sql.DriverManager.getConnection(url,"pki_test",MySqlSupport.password())) {
            assertThat(c.getMetaData().getDatabaseProductName()).isEqualTo("MySQL");
            System.out.println("MySQL " + c.getMetaData().getDatabaseProductVersion() + " upgraded V4 to V" + current.info().current().getVersion());
        }
    }
    @Autowired
    private Flyway flyway;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private com.pki.ca.repository.CertificateProfileRepository profileRepository;

    @Test
    @DisplayName("Verify all Flyway migrations run on real MySQL 8 and verify persistence")
    void testFlywayAndPersistenceOnRealMySql() {

        assertThat(flyway).isNotNull();
        assertThat(userRepository).isNotNull();
        assertThat(roleRepository).isNotNull();

        // 1. Verify Flyway info on MySQL 8
        var applied = flyway.info().applied();
        assertThat(applied).hasSizeGreaterThanOrEqualTo(9);
        assertThat(applied).anyMatch(m -> m.getVersion().getVersion().equals("1"));
        assertThat(applied).anyMatch(m -> m.getVersion().getVersion().equals("2"));
        assertThat(applied).anyMatch(m -> m.getVersion().getVersion().equals("3"));

        // 2. Verify seeded roles on MySQL 8
        for (RoleName roleName : RoleName.values()) {
            assertThat(roleRepository.findByName(roleName)).isPresent();
        }

        // 3. Verify seeded profiles on MySQL 8
        if (profileRepository != null) {
            assertThat(profileRepository.existsByProfileCode("TLS_SERVER")).isTrue();
            assertThat(profileRepository.existsByProfileCode("CODE_SIGNING")).isTrue();
        }

        // 4. Test disposable entity persistence on MySQL 8
        String testUsername = "mysql_disposable_user";
        userRepository.findByUsername(testUsername).ifPresent(userRepository::delete);

        Role auditorRole = roleRepository.findByName(RoleName.ROLE_AUDITOR).orElseThrow();
        User testUser = new User(testUsername, "mysql.test@pki.local", "hashedPassword123", "MySQL Tester");
        testUser.setStatus(UserStatus.ACTIVE);
        testUser.setRoles(Set.of(auditorRole));

        User saved = userRepository.save(testUser);
        assertThat(saved.getId()).isNotNull();

        User retrieved = userRepository.findById(saved.getId()).orElseThrow();
        assertThat(retrieved.getUsername()).isEqualTo(testUsername);
        assertThat(retrieved.hasRole(RoleName.ROLE_AUDITOR)).isTrue();
        assertThat(retrieved.getVersion()).isEqualTo(0);

        // Clean up disposable entity
        userRepository.delete(retrieved);
        assertThat(userRepository.findByUsername(testUsername)).isEmpty();
    }
}
