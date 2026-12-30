package com.rentwear.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.rentwear.RentWearApplication;

/** Khởi động app như lúc deploy (profile prod, không có db/seed) với một database trống. */
class DeployStartupIntegrationTest extends PostgresIntegrationTest {
    @Autowired
    private PostgreSQLContainer postgres;

    @Test
    void emptyDatabase_prodProfile_runsEveryMigrationAndPassesHibernateValidation() throws Exception {
        String database = "deploy" + next();
        jdbc.execute("CREATE DATABASE " + database);
        String url = postgres.getJdbcUrl().replace("/" + postgres.getDatabaseName(), "/" + database);

        // Hibernate validate chạy lúc khởi động: entity lệch bảng thì run() ném lỗi
        try (ConfigurableApplicationContext app = new SpringApplicationBuilder(RentWearApplication.class).run(
                "--spring.profiles.active=prod", "--server.port=0", "--spring.datasource.url=" + url,
                "--spring.datasource.username=" + postgres.getUsername(),
                "--spring.datasource.password=" + postgres.getPassword(),
                "--app.jwt.secret=integration-test-only-secret-0123456789abcdef", "--app.mail.api-key=")) {
            assertThat(app.getEnvironment().getProperty("spring.jpa.hibernate.ddl-auto")).isEqualTo("validate");
            Flyway flyway = app.getBean(Flyway.class);
            assertThat(flyway.info().pending()).isEmpty();
            assertThat(Arrays.stream(flyway.info().applied()).map(MigrationInfo::getScript))
                    .containsExactlyInAnyOrderElementsOf(scripts("migration", "demo"));
            assertThat(app.getBean(JdbcTemplate.class).queryForObject("SELECT count(*) FROM users", Long.class))
                    .as("không có tài khoản mẫu của db/seed").isZero();
        }
    }

    /** Tên mọi file .sql trong các thư mục db/... */
    private static List<String> scripts(String... folders) throws Exception {
        PathMatchingResourcePatternResolver files = new PathMatchingResourcePatternResolver();
        List<String> names = new ArrayList<>();
        for (String folder : folders) {
            for (Resource file : files.getResources("classpath:db/" + folder + "/V*.sql")) {
                names.add(file.getFilename());
            }
        }
        assertThat(names).hasSizeGreaterThanOrEqualTo(20);
        return names;
    }
}
