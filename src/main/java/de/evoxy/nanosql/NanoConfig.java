package de.evoxy.nanosql;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class NanoConfig {
    private String jdbcUrl;
    private String username;
    private String password;

    private int poolSize = 10;
    private long connectionTimeout = 5000;

    private boolean useCache = true;
    private int cacheSize = 1000;

    private final Map<String, String> dataSourceProperty = new ConcurrentHashMap<>();

    public NanoConfig url(String url) {
        this.jdbcUrl = url;
        return this;
    }

    public NanoConfig address(String host, int port, String database) {
        this.jdbcUrl = String.format("jdbc:mysql://%s:%d/%s", host, port, database);
        return this;
    }

    public NanoConfig auth(String user, String pass) {
        this.username = user;
        this.password = pass;
        return this;
    }

    public NanoConfig poolSettings(int size, long timeoutMs) {
        this.poolSize = size;
        this.connectionTimeout = timeoutMs;
        return this;
    }

    public NanoConfig property(String propertyName, String value){
        this.dataSourceProperty.put(propertyName, value);
        return this;
    }

    public NanoConfig useStandardProperties(){
        property("cachePrepStmts", "true");
        property("prepStmtCacheSize", "250");
        return this;
    }

    public NanoConfig cache(boolean enabled){
        this.useCache = enabled;
        return this;
    }

    public NanoConfig cacheSize(int size){
        this.cacheSize = size;
        return this;
    }

    public boolean isUseCache() { return useCache; }
    public int getCacheSize() { return cacheSize; }
    Map<String, String> getDataSourceProperty() { return dataSourceProperty; }
    String getJdbcUrl() { return jdbcUrl; }
    String getUsername() { return username; }
    String getPassword() { return password; }
    int getPoolSize() { return poolSize; }
    long getConnectionTimeout() { return connectionTimeout; }
}