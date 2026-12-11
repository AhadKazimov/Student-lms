package com.educationalproject.studentlms.db;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.sql.Connection;
import java.sql.DriverManager;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * db/schema.sql is the readable picture of the schema; Flyway's migrations are what actually builds it.
 * This loads schema.sql into a scratch database and checks that the app's database has exactly the same
 * tables, columns, indexes and foreign keys. On GitHub the app's database is built only by the migrations,
 * so this proves they match the snapshot; locally it proves your lms_db does.
 * When you add a migration, update db/schema.sql to match.
 */
@SpringBootTest
class SchemaSnapshotTest {

    private static final String SCRATCH = "lms_schema_check";

    @Autowired JdbcTemplate jdbc;
    @Autowired Flyway flyway;
    @Value("${spring.datasource.url}") String url;
    @Value("${spring.datasource.username}") String user;
    @Value("${spring.datasource.password:}") String password;

    @Test
    void everyMigrationIsApplied() {
        assertThat(flyway.info().pending()).as("migrations not yet applied").isEmpty();
        assertThat(flyway.info().current()).isNotNull();
    }

    @Test
    void databaseMatchesSchemaSql() throws Exception {
        String live = jdbc.queryForObject("SELECT DATABASE()", String.class);
        jdbc.execute("DROP DATABASE IF EXISTS " + SCRATCH);
        jdbc.execute("CREATE DATABASE " + SCRATCH + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci");
        try {
            String scratchUrl = url.replaceFirst("/" + live + "(?=$|\\?)", "/" + SCRATCH);
            try (Connection c = DriverManager.getConnection(scratchUrl, user, password)) {
                ScriptUtils.executeSqlScript(c, new FileSystemResource("db/schema.sql"));
            }
            assertThat(describe(SCRATCH)).as("schema.sql loaded").hasSizeGreaterThan(100);
            assertThat(describe(live)).as("tables and columns").containsExactlyElementsOf(describe(SCRATCH));
            assertThat(indexes(live)).as("indexes").containsExactlyElementsOf(indexes(SCRATCH));
            assertThat(foreignKeys(live)).as("foreign keys").containsExactlyElementsOf(foreignKeys(SCRATCH));
        } finally {
            jdbc.execute("DROP DATABASE IF EXISTS " + SCRATCH);
        }
    }

    private List<String> describe(String schema) {
        return jdbc.queryForList("""
                SELECT CONCAT_WS(' | ', table_name, column_name, column_type, is_nullable,
                                 IFNULL(column_default, 'NULL'), extra, IFNULL(collation_name, '-'))
                FROM information_schema.columns
                WHERE table_schema = ? AND table_name <> 'flyway_schema_history'
                ORDER BY table_name, column_name
                """, String.class, schema);
    }

    private List<String> indexes(String schema) {
        return jdbc.queryForList("""
                SELECT CONCAT_WS(' | ', table_name, index_name, seq_in_index, column_name, non_unique)
                FROM information_schema.statistics
                WHERE table_schema = ? AND table_name <> 'flyway_schema_history'
                ORDER BY table_name, index_name, seq_in_index
                """, String.class, schema);
    }

    private List<String> foreignKeys(String schema) {
        return jdbc.queryForList("""
                SELECT CONCAT_WS(' | ', k.table_name, k.column_name, k.referenced_table_name, k.referenced_column_name,
                                 r.delete_rule, r.update_rule)
                FROM information_schema.key_column_usage k
                JOIN information_schema.referential_constraints r
                  ON r.constraint_schema = k.constraint_schema AND r.constraint_name = k.constraint_name
                WHERE k.table_schema = ? AND k.referenced_table_name IS NOT NULL
                ORDER BY k.table_name, k.column_name, k.referenced_table_name
                """, String.class, schema);
    }
}
