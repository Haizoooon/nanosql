package de.evoxy.nanosql.type;

public enum SqlType {
    STRING("VARCHAR(255)"),
    INT("INT"),
    LONG("BIGINT"),
    BOOLEAN("TINYINT(1)"),
    UUID("VARCHAR(36)"),
    TEXT("LONGTEXT");

    private final String sqlDefinition;
    SqlType(String sqlDefinition) { this.sqlDefinition = sqlDefinition; }
    public String getSqlDefinition() { return sqlDefinition; }

    public static SqlType fromClass(Class<?> type) {
        if (type == String.class) return STRING;
        if (type == int.class || type == Integer.class) return INT;
        if (type == long.class || type == Long.class) return LONG;
        if (type == boolean.class || type == Boolean.class) return BOOLEAN;
        if (type == java.util.UUID.class) return UUID;
        return TEXT;
    }
}
