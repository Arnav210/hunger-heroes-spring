package com.open.spring.mvc.traininghub;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Component
@Order(12)
public class TrainingHubSessionInit implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(TrainingHubSessionInit.class);

    @Autowired
    private DataSource dataSource;

    @Autowired
    private TrainingHubSessionRepository repo;

    @Override
    public void run(String... args) {
        ensureTableExists();
        seedIfEmpty();
    }

    private void ensureTableExists() {
        if (dataSource == null) {
            return;
        }

        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            String createTable = "CREATE TABLE IF NOT EXISTS training_hub_sessions ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "person_id INTEGER,"
                    + "person_uid TEXT,"
                    + "player_name VARCHAR(100),"
                    + "level_id VARCHAR(80) NOT NULL,"
                    + "checkpoints_visited INTEGER NOT NULL,"
                    + "checkpoints_total INTEGER NOT NULL,"
                    + "dialogues_completed INTEGER NOT NULL,"
                    + "time_played_seconds INTEGER NOT NULL,"
                    + "completion_rate INTEGER NOT NULL,"
                    + "completed BOOLEAN NOT NULL,"
                    + "classifier_attempts INTEGER NOT NULL DEFAULT 0,"
                    + "classifier_correct INTEGER NOT NULL DEFAULT 0,"
                    + "classifier_bonus_score INTEGER NOT NULL DEFAULT 0,"
                    + "score INTEGER NOT NULL,"
                    + "details TEXT,"
                    + "payload TEXT,"
                    + "created_at DATETIME NOT NULL"
                    + ");";

            statement.execute(createTable);
            ensureColumnExists(connection, statement, "classifier_attempts", "INTEGER NOT NULL DEFAULT 0");
            ensureColumnExists(connection, statement, "classifier_correct", "INTEGER NOT NULL DEFAULT 0");
            ensureColumnExists(connection, statement, "classifier_bonus_score", "INTEGER NOT NULL DEFAULT 0");
            ensureColumnExists(connection, statement, "payload", "TEXT");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_training_hub_sessions_level ON training_hub_sessions (level_id);");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_training_hub_sessions_person ON training_hub_sessions (person_id, created_at);");
            log.info("Ensured training_hub_sessions table exists");
        } catch (SQLException exception) {
            log.warn("Training Hub sessions table setup encountered an issue — {}", exception.getMessage());
        }
    }

    private void ensureColumnExists(
            Connection connection,
            Statement statement,
            String columnName,
            String columnDefinition) throws SQLException {
        if (hasColumn(connection, columnName)) {
            return;
        }

        statement.execute("ALTER TABLE training_hub_sessions ADD COLUMN " + columnName + " " + columnDefinition);
        log.info("Ensured training_hub_sessions.{} column exists", columnName);
    }

    private boolean hasColumn(Connection connection, String columnName) throws SQLException {
        try (Statement pragmaStatement = connection.createStatement();
                ResultSet resultSet = pragmaStatement.executeQuery("PRAGMA table_info(training_hub_sessions)")) {
            while (resultSet.next()) {
                if (columnName.equalsIgnoreCase(resultSet.getString("name"))) {
                    return true;
                }
            }
        }
        return false;
    }

    private void seedIfEmpty() {
        try {
            if (repo.count() == 0L) {
                TrainingHubSession[] seeds = TrainingHubSession.init();
                for (TrainingHubSession session : seeds) {
                    repo.save(session);
                }
                log.info("Training Hub: seeded {} sample sessions", seeds.length);
            }
        } catch (Exception exception) {
            log.warn("Training Hub session seed encountered an issue — {}", exception.getMessage());
        }
    }
}