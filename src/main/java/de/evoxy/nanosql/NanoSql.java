package de.evoxy.nanosql;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import de.evoxy.nanosql.datastore.NanoDatastore;

public class NanoSql {

    public static NanoDatastore createDatastore(NanoConfig config) {
        HikariConfig hikari = new HikariConfig();

        hikari.setJdbcUrl(config.getJdbcUrl());
        hikari.setUsername(config.getUsername());
        hikari.setPassword(config.getPassword());

        hikari.setDriverClassName("com.mysql.cj.jdbc.Driver");
        hikari.setMaximumPoolSize(config.getPoolSize());
        hikari.setConnectionTimeout(config.getConnectionTimeout());

        hikari.addDataSourceProperty("cachePrepStmts", "true");
        hikari.addDataSourceProperty("prepStmtCacheSize", "250");

        return new NanoDatastore(new HikariDataSource(hikari), config);
    }

}
