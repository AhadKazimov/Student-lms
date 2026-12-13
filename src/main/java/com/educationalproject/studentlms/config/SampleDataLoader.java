package com.educationalproject.studentlms.config;

import com.educationalproject.studentlms.util.InputValidation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceUtils;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * Loads the sample data (src/main/resources/sample-data) at startup when {@code app.sample-data.password} is set,
 * for trying the LMS by hand, for example in Docker (SAMPLE_PASSWORD in .env). Every sample account gets that
 * password. Loaded once: if any sample account exists, nothing is done. All of it goes in, or none of it.
 * Off by default; never set it on a real university's database.
 */
@Component
public class SampleDataLoader implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SampleDataLoader.class);
    static final String SAMPLE_DOMAIN = "@sample.university.edu";

    private final DataSource dataSource;
    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final TransactionTemplate tx;
    private final String password;

    public SampleDataLoader(DataSource dataSource, JdbcTemplate jdbc, PasswordEncoder passwordEncoder,
                            PlatformTransactionManager transactionManager,
                            @Value("${app.sample-data.password:}") String password) {
        this.dataSource = dataSource;
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.tx = new TransactionTemplate(transactionManager);
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (password == null || password.isBlank()) {
            return;
        }
        if (isLoaded()) {
            log.info("Sample data is already loaded: nothing to do.");
            return;
        }
        try {
            load(password);
            log.info("Sample data loaded: {} sample accounts, {} sample sections. They log in with the sample password.",
                    jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE email LIKE ?", Long.class, "%" + SAMPLE_DOMAIN),
                    jdbc.queryForObject("SELECT COUNT(*) FROM course_sections cs JOIN courses c ON c.id = cs.course_id "
                            + "WHERE c.description LIKE 'Sample data%'", Long.class));
        } catch (RuntimeException e) {
            // The app still starts; the database is left as it was.
            log.error("Sample data not loaded: {}", e.getMessage());
        }
    }

    public boolean isLoaded() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE email LIKE ?", Long.class, "%" + SAMPLE_DOMAIN);
        return count != null && count > 0;
    }

    /** Loads base.sql and seed.sql in one transaction, with every new account on the given password. */
    public void load(String password) {
        InputValidation.requirePassword(password, "The sample password (app.sample-data.password)");
        String hash = passwordEncoder.encode(password);
        tx.executeWithoutResult(status -> {
            Connection connection = DataSourceUtils.getConnection(dataSource);
            try {
                try (PreparedStatement set = connection.prepareStatement("SET @hash = ?")) {
                    set.setString(1, hash);
                    set.execute();
                }
                for (String file : new String[]{"sample-data/base.sql", "sample-data/seed.sql"}) {
                    ScriptUtils.executeSqlScript(connection,
                            new EncodedResource(new ClassPathResource(file), StandardCharsets.UTF_8));
                }
            } catch (SQLException e) {
                throw new IllegalStateException("Could not set the sample password: " + e.getMessage(), e);
            } finally {
                DataSourceUtils.releaseConnection(connection, dataSource);
            }
        });
    }
}
