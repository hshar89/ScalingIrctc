package org.learning.util;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.SQLException;

public final class DataSourceUtil {

    private static final HikariDataSource PRIMARY;
    private static final HikariDataSource REPLICA;

    static {
        HikariConfig primaryConfig = new HikariConfig();
        primaryConfig.setJdbcUrl(System.getProperty("db.primary.url", "jdbc:postgresql://localhost:5432/irctc"));
        primaryConfig.setUsername(System.getProperty("db.primary.username", "postgres"));
        primaryConfig.setPassword(System.getProperty("db.primary.password", "postgres"));
        primaryConfig.setMaximumPoolSize(20);
        primaryConfig.setMinimumIdle(5);
        primaryConfig.setConnectionTimeout(30000);
        primaryConfig.setIdleTimeout(600000);
        primaryConfig.setMaxLifetime(1800000);
        PRIMARY = new HikariDataSource(primaryConfig);

        HikariConfig replicaConfig = new HikariConfig();
        replicaConfig.setJdbcUrl(System.getProperty("db.replica.url", "jdbc:postgresql://localhost:5432/irctc"));
        replicaConfig.setUsername(System.getProperty("db.replica.username", "postgres"));
        replicaConfig.setPassword(System.getProperty("db.replica.password", "postgres"));
        replicaConfig.setReadOnly(true);
        replicaConfig.setMaximumPoolSize(30);
        replicaConfig.setMinimumIdle(5);
        replicaConfig.setConnectionTimeout(30000);
        replicaConfig.setIdleTimeout(600000);
        replicaConfig.setMaxLifetime(1800000);
        REPLICA = new HikariDataSource(replicaConfig);
    }

    private DataSourceUtil() {
    }

    public static Connection getConnection() throws SQLException {
        return PRIMARY.getConnection();
    }

    public static Connection getReadConnection() throws SQLException {
        return REPLICA.getConnection();
    }

    public static javax.sql.DataSource getDataSource() {
        return PRIMARY;
    }

    public static void shutdown() {
        PRIMARY.close();
        REPLICA.close();
    }
}
