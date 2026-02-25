package de.evoxy.nanosql.datastore;

import com.google.common.reflect.ClassPath;
import com.zaxxer.hikari.HikariDataSource;
import de.evoxy.nanosql.NanoConfig;
import de.evoxy.nanosql.annotations.Column;
import de.evoxy.nanosql.annotations.Id;
import de.evoxy.nanosql.annotations.Table;
import de.evoxy.nanosql.models.EntityModel;
import de.evoxy.nanosql.models.registry.ModelRegistry;
import de.evoxy.nanosql.query.Query;
import de.evoxy.nanosql.query.QueryBuilder;
import de.evoxy.nanosql.type.SqlType;

import javax.sql.DataSource;
import java.lang.reflect.Field;
import java.sql.*;
import java.util.*;

public class NanoDatastore {

    private final DataSource dataSource;

    private final NanoCache entityCache;
    private final boolean cacheEnabled;

    public NanoDatastore(HikariDataSource dataSource, NanoConfig config) {
        this.dataSource = dataSource;
        this.cacheEnabled = config.isUseCache();
        this.entityCache = new NanoCache(config.getCacheSize());
    }

    public void ensureIndex(Class<?> clazz) {
        createTable(clazz);
    }

    public void ensureIndexes(Class<?>... classes) {
        for (Class<?> clazz : classes) {
            ensureIndex(clazz);
        }
    }

    public void ensurePackage(String packageName) {
        try {
            ClassPath cp = ClassPath.from(Thread.currentThread().getContextClassLoader());
            for (ClassPath.ClassInfo info : cp.getTopLevelClassesRecursive(packageName)) {
                Class<?> clazz = info.load();
                if (clazz.isAnnotationPresent(Table.class)) {
                    ensureIndex(clazz);
                }
            }
        } catch (Exception e) {
            throw new RuntimeException("Fehler beim Scannen des Packages: " + packageName, e);
        }
    }

    public void createTable(Class<?> clazz) {
        EntityModel<?> model = ModelRegistry.getModel(clazz);
        StringBuilder sql = new StringBuilder("CREATE TABLE IF NOT EXISTS ")
                .append(model.getTableName())
                .append(" (");

        List<String> columnDefinitions = new ArrayList<>();

        for (Map.Entry<String, java.lang.reflect.Field> entry : model.getColumnMapping().entrySet()) {
            String colName = entry.getKey();
            java.lang.reflect.Field field = entry.getValue();

            // 1. SqlType ermitteln
            SqlType type = SqlType.fromClass(field.getType());
            String definition = type.getSqlDefinition();

            if (type == SqlType.STRING && field.isAnnotationPresent(Column.class)) {
                int length = field.getAnnotation(Column.class).length();
                definition = "VARCHAR(" + length + ")";
            }

            StringBuilder colDef = new StringBuilder(colName)
                    .append(" ")
                    .append(definition);

            if (field.isAnnotationPresent(Column.class) && !field.getAnnotation(Column.class).nullable()) {
                colDef.append(" NOT NULL");
            }

            if (field.isAnnotationPresent(Id.class)) {
                colDef.append(" PRIMARY KEY");
                if (field.getAnnotation(Id.class).autoIncrement() &&
                        (field.getType() == int.class || field.getType() == long.class)) {
                    colDef.append(" AUTO_INCREMENT");
                }
            }

            columnDefinitions.add(colDef.toString());
        }

        sql.append(String.join(", ", columnDefinitions));
        sql.append(")");

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement()) {
            stmt.execute(sql.toString());
            System.out.println("✅ Schema ensured for: " + model.getTableName());
        } catch (SQLException e) {
            throw new RuntimeException("Cannot create table '" + model.getTableName() + "'", e);
        }
    }

    public <T> Query<T> find(Class<T> entityClass) {
        return new QueryBuilder<>(this, entityClass);
    }

    private void executeInsert(Object entity, EntityModel<?> model) throws SQLException, IllegalAccessException {
        Map<String, Field> columns = model.getColumnMapping();
        StringBuilder sql = new StringBuilder("INSERT INTO ")
                .append(model.getTableName()).append(" (");

        StringBuilder values = new StringBuilder(" VALUES (");
        List<Object> params = new ArrayList<>();

        for (Map.Entry<String, Field> entry : columns.entrySet()) {
            Field field = entry.getValue();
            if (field.isAnnotationPresent(Id.class) && field.getAnnotation(Id.class).autoIncrement()) {
                continue;
            }
            sql.append(entry.getKey()).append(", ");
            values.append("?, ");
            params.add(field.get(entity));
        }

        sql.setLength(sql.length() - 2);
        values.setLength(values.length() - 2);
        sql.append(")").append(values).append(")");

        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql.toString(), Statement.RETURN_GENERATED_KEYS)) {

            for (int i = 0; i < params.size(); i++) {
                stmt.setObject(i + 1, params.get(i));
            }

            stmt.executeUpdate();

            try (ResultSet generatedKeys = stmt.getGeneratedKeys()) {
                if (generatedKeys.next() && model.getIdField() != null) {
                    Object key = generatedKeys.getObject(1);
                    Field idField = model.getIdField();

                    if (key instanceof Number) {
                        Number num = (Number) key;
                        Class<?> targetType = idField.getType();

                        if (targetType == long.class || targetType == Long.class) {
                            idField.set(entity, num.longValue());
                        } else if (targetType == int.class || targetType == Integer.class) {
                            idField.set(entity, num.intValue());
                        } else {
                            idField.set(entity, key);
                        }
                    } else {
                        idField.set(entity, key);
                    }
                }
            }
        }
    }

    private void executeUpdate(Object entity, EntityModel<?> model) throws SQLException, IllegalAccessException {
        Map<String, Field> columns = model.getColumnMapping();
        Field idField = model.getIdField();

        if (idField == null) throw new RuntimeException("Update nicht möglich: Keine @Id für " + model.getTableName() + " definiert!");

        StringBuilder sql = new StringBuilder("UPDATE ")
                .append(model.getTableName()).append(" SET ");

        List<Object> params = new ArrayList<>();

        for (Map.Entry<String, Field> entry : columns.entrySet()) {
            Field field = entry.getValue();
            if (field.equals(idField)) continue;

            sql.append(entry.getKey()).append(" = ?, ");
            params.add(field.get(entity));
        }

        sql.setLength(sql.length() - 2);
        sql.append(" WHERE ").append(model.getColumnName(idField)).append(" = ?");

        params.add(idField.get(entity));

        try (Connection conn = getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql.toString())) {

            for (int i = 0; i < params.size(); i++) {
                stmt.setObject(i + 1, params.get(i));
            }

            int affectedRows = stmt.executeUpdate();
            if (affectedRows == 0) {
                System.out.println("⚠️ Warnung: Update ausgeführt, aber kein Datensatz mit dieser ID gefunden.");
            }
        }
    }

    public void save(Object entity) {
        EntityModel<?> model = ModelRegistry.getModel(entity.getClass());
        Field idField = model.getIdField();

        try {
            Object idValue = (idField != null) ? idField.get(entity) : null;

            if (idValue == null || (idValue instanceof Number && ((Number) idValue).longValue() == 0)) {
                executeInsert(entity, model);
            } else {
                executeUpdate(entity, model);
            }

            if (cacheEnabled) {
                Object id = getIdValue(entity);
                if (id != null && !isNew(id)) {
                    entityCache.put(entity.getClass(), id, entity);
                }
            }
        } catch (IllegalAccessException | SQLException e) {
            throw new RuntimeException("Save fehlgeschlagen", e);
        }
    }

    public void delete(Object entity) {
        EntityModel<?> model = ModelRegistry.getModel(entity.getClass());
        java.lang.reflect.Field idField = model.getIdField();

        if (idField == null) {
            throw new RuntimeException("Löschen nicht möglich: Keine @Id für " + model.getTableName() + " definiert!");
        }

        try {
            Object idValue = idField.get(entity);
            if (idValue == null) {
                System.err.println("[NanoSql] Warnung: Löschen abgebrochen, da das Objekt keine ID hat.");
                return;
            }

            String sql = "DELETE FROM " + model.getTableName() +
                    " WHERE " + model.getColumnName(idField) + " = ?";

            try (Connection conn = getConnection();
                 PreparedStatement stmt = conn.prepareStatement(sql)) {

                stmt.setObject(1, idValue);
                int affectedRows = stmt.executeUpdate();

                if (affectedRows > 0) {
                    System.out.println("✅ Datensatz aus " + model.getTableName() + " gelöscht (ID: " + idValue + ")");
                }

                if (cacheEnabled) {
                    Object id = getIdValue(entity);
                    entityCache.remove(entity.getClass(), id);
                }

            }
        } catch (IllegalAccessException | SQLException e) {
            throw new RuntimeException("Fehler beim Löschen des Objekts", e);
        }
    }

    public Connection getConnection() throws SQLException {
        return dataSource.getConnection();
    }

    public static class NanoCache {
        private final int maxSize;
        private final Map<String, Object> map;

        public NanoCache(int size) {
            this.maxSize = size;
            this.map = Collections.synchronizedMap(new LinkedHashMap<String, Object>(size, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Object> eldest) {
                    return size() > maxSize;
                }
            });
        }

        public void put(Class<?> clazz, Object id, Object entity) {
            map.put(clazz.getName() + ":" + id, entity);
        }

        public Object get(Class<?> clazz, Object id) {
            return map.get(clazz.getName() + ":" + id);
        }

        public void remove(Class<?> clazz, Object id) {
            map.remove(clazz.getName() + ":" + id);
        }

        public void invalidate(Class<?> clazz) {
            String prefix = clazz.getName() + ":";
            map.keySet().removeIf(key -> key.startsWith(prefix));
        }

        public void clear() {
            map.clear();
        }
    }

    public Object getIdValue(Object entity) {
        try {
            EntityModel<?> model = ModelRegistry.getModel(entity.getClass());
            java.lang.reflect.Field idField = model.getIdField();

            if (idField == null) {
                throw new RuntimeException("Klasse " + entity.getClass().getSimpleName() + " hat kein @Id Feld!");
            }

            if (!idField.canAccess(entity)) {
                idField.setAccessible(true);
            }

            return idField.get(entity);
        } catch (IllegalAccessException e) {
            throw new RuntimeException("Konnte ID-Wert nicht auslesen", e);
        }
    }

    private boolean isNew(Object id) {
        if (id == null) return true;
        if (id instanceof Number) return ((Number) id).longValue() == 0;
        return false;
    }

    public NanoCache getCache() {
        return entityCache;
    }

    public boolean isCacheEnabled() {
        return cacheEnabled;
    }
}
