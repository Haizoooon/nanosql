package de.evoxy.nanosql.query;

import de.evoxy.nanosql.datastore.NanoDatastore;
import de.evoxy.nanosql.models.EntityModel;
import de.evoxy.nanosql.models.registry.ModelRegistry;
import de.evoxy.nanosql.update.UpdateOperations;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.*;

public class QueryBuilder<T> implements Query<T> {
    private final NanoDatastore datastore;
    private final EntityModel<T> model;
    private final Class<T> clazz;

    private boolean bypassCache = false;

    private final List<Filter> filters = new ArrayList<>();
    private String orderBy;
    private Integer limit;

    public QueryBuilder(NanoDatastore datastore, Class<T> clazz) {
        this.datastore = datastore;
        this.clazz = clazz;
        this.model = ModelRegistry.getModel(clazz);
    }

    public Query<T> bypassCache() {
        this.bypassCache = true;
        return this;
    }

    @Override
    public Query<T> filter(String condition, Object value) {
        String formattedCondition = condition.trim();
        if (!formattedCondition.contains(" ") &&
                !formattedCondition.endsWith(">") &&
                !formattedCondition.endsWith("<")) {
            formattedCondition += " =";
        }
        filters.add(new Filter(formattedCondition, value));
        return this;
    }

    @Override
    public Query<T> sort(String order) {
        this.orderBy = order;
        return this;
    }

    @Override
    public Query<T> limit(int limit) {
        this.limit = limit;
        return this;
    }

    @Override
    public Query<T> offset(int offset) {
        return null;
    }

    @Override
    public List<T> asList() {
        String sql = buildSelectSQL();
        List<T> results = new ArrayList<>();

        try (Connection conn = datastore.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql)) {

            for (int i = 0; i < filters.size(); i++) {
                stmt.setObject(i + 1, filters.get(i).value);
            }

            try (ResultSet rs = stmt.executeQuery()) {
                while (rs.next()) {
                    results.add(mapResultSetToEntity(rs));
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Fehler bei der Query-Ausführung", e);
        }
        return results;
    }

    public Optional<T> findFirst() {
        if (datastore.isCacheEnabled()) {
            // Prüfen, ob einer der Filter die ID ist (z.B. "id =" oder "id")
            for (Filter f : filters) {
                if (f.condition.startsWith(model.getColumnName(model.getIdField()))) {
                    T cached = (T) datastore.getCache().get(clazz, f.value);
                    if (cached != null) return Optional.of(cached);
                }
            }
        }

        List<T> results = asList();
        if (!results.isEmpty()) {
            T entity = results.get(0);
            datastore.getCache().put(clazz, datastore.getIdValue(entity), entity);
            return Optional.of(entity);
        }
        return Optional.empty();
    }

    @Override
    public long count() {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM ")
                .append(model.getTableName())
                .append(" WHERE 1=1");

        for (Filter f : filters) {
            sql.append(" AND ").append(f.condition).append(" ?");
        }

        try (Connection conn = datastore.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql.toString())) {

            for (int i = 0; i < filters.size(); i++) {
                stmt.setObject(i + 1, filters.get(i).value);
            }

            try (ResultSet rs = stmt.executeQuery()) {
                if (rs.next()) {
                    return rs.getLong(1);
                }
            }
        } catch (SQLException e) {
            throw new RuntimeException("Count-Abfrage fehlgeschlagen", e);
        }
        return 0;
    }

    private String buildSelectSQL() {
        StringBuilder sql = new StringBuilder("SELECT * FROM ")
                .append(model.getTableName())
                .append(" WHERE 1=1");

        for (Filter f : filters) {
            String input = f.condition.trim();
            String[] parts = input.split(" ", 2);
            String identifier = parts[0];
            String operator = parts.length > 1 ? " " + parts[1] : " =";

            sql.append(" AND ").append(resolveColumn(identifier)).append(operator).append(" ?");
        }

        if (orderBy != null) {
            String cleanOrder = orderBy.trim();
            boolean desc = cleanOrder.startsWith("-");
            String fieldOrColumn = desc ? cleanOrder.substring(1) : cleanOrder;

            sql.append(" ORDER BY ")
                    .append(resolveColumn(fieldOrColumn))
                    .append(desc ? " DESC" : " ASC");
        }

        if (limit != null) sql.append(" LIMIT ").append(limit);

        return sql.toString();
    }

    private String resolveColumn(String identifier) {
        if (model.getColumnMapping().containsKey(identifier)) {
            return identifier;
        }

        return model.getColumnMapping().entrySet().stream()
                .filter(entry -> entry.getValue().getName().equals(identifier))
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(identifier);
    }

    private static class Filter {
        String condition; Object value;
        Filter(String c, Object v) { this.condition = c; this.value = v; }
    }

    private T mapResultSetToEntity(ResultSet rs) {
        try {
            T entity = clazz.getDeclaredConstructor().newInstance();

            for (Map.Entry<String, java.lang.reflect.Field> entry : model.getColumnMapping().entrySet()) {
                String columnName = entry.getKey();
                java.lang.reflect.Field field = entry.getValue();

                Object value = rs.getObject(columnName);

                if (value != null) {
                    field.set(entity, value);
                }
            }
            return entity;
        } catch (Exception e) {
            throw new RuntimeException("Fehler beim Mapping des ResultSets auf " + clazz.getSimpleName(), e);
        }
    }

    @Override
    public void deleteAll() {
        StringBuilder sql = new StringBuilder("DELETE FROM ")
                .append(model.getTableName())
                .append(" WHERE 1=1");

        for (Filter f : filters) {
            sql.append(" AND ").append(resolveColumn(f.condition.split(" ")[0]))
                    .append(f.condition.contains(" ") ? f.condition.substring(f.condition.indexOf(" ")) : " =")
                    .append(" ?");
        }

        try (Connection conn = datastore.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql.toString())) {

            for (int i = 0; i < filters.size(); i++) {
                stmt.setObject(i + 1, filters.get(i).value);
            }

            int count = stmt.executeUpdate();
            System.out.println("✅ " + count + " Datensätze wurden gelöscht.");
        } catch (SQLException e) {
            throw new RuntimeException("Mass-Delete fehlgeschlagen", e);
        }
    }

    @Override
    public Query<T> update(UpdateOperations<T> operations) {
        Map<String, UpdateOperations.UpdateEntry> updates = operations.getUpdates();
        if (updates.isEmpty()) {
            return this;
        }

        StringBuilder sql = new StringBuilder("UPDATE ")
                .append(model.getTableName())
                .append(" SET ");

        List<Object> params = new ArrayList<>();
        StringJoiner setJoiner = new StringJoiner(", ");

        for (Map.Entry<String, UpdateOperations.UpdateEntry> entry : updates.entrySet()) {
            String columnName = resolveColumn(entry.getKey());
            UpdateOperations.UpdateEntry op = entry.getValue();

            if (op.type == UpdateOperations.UpdateEntry.Type.INC) {
                setJoiner.add(columnName + " = " + columnName + " + ?");
            } else {
                setJoiner.add(columnName + " = ?");
            }
            params.add(op.value);
        }
        sql.append(setJoiner.toString());

        sql.append(" WHERE 1=1");
        for (Filter f : filters) {
            String input = f.condition.trim();
            String identifier;
            String operator;

            if (input.contains(" ")) {
                int firstSpace = input.indexOf(" ");
                identifier = input.substring(0, firstSpace);
                operator = " " + input.substring(firstSpace).trim();
            } else if (input.endsWith("=") || input.endsWith(">") || input.endsWith("<")) {
                identifier = input.split("[<>=]")[0];
                operator = input.substring(identifier.length());
            } else {
                identifier = input;
                operator = " =";
            }

            sql.append(" AND ").append(resolveColumn(identifier)).append(operator).append(" ?");
            params.add(f.value);
        }

        try (Connection conn = datastore.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql.toString())) {

            for (int i = 0; i < params.size(); i++) {
                stmt.setObject(i + 1, params.get(i));
            }

            int affected = stmt.executeUpdate();

            if (affected > 0 && datastore.isCacheEnabled()) {
                datastore.getCache().invalidate(clazz);
            }

            System.out.println("✅ Update erfolgreich: " + affected + " Zeilen in " + model.getTableName());

        } catch (SQLException e) {
            System.err.println("❌ SQL Error in Update: " + sql.toString());
            throw new RuntimeException("Update konnte nicht ausgeführt werden", e);
        }
        return this;
    }

    @Override
    public boolean exists() {
        if (datastore.isCacheEnabled()) {
            for (Filter f : filters) {
                if (f.condition.startsWith(model.getColumnName(model.getIdField()))) {
                    if (datastore.getCache().get(clazz, f.value) != null) return true;
                }
            }
        }

        StringBuilder sql = new StringBuilder("SELECT 1 FROM ")
                .append(model.getTableName())
                .append(" WHERE 1=1");

        List<Object> params = new ArrayList<>();
        for (Filter f : filters) {
            String input = f.condition.trim();
            String identifier = input.split("[ <>=]")[0];
            String operator = input.substring(identifier.length()).isEmpty() ? " =" : input.substring(identifier.length());

            sql.append(" AND ").append(resolveColumn(identifier)).append(operator).append(" ?");
            params.add(f.value);
        }

        sql.append(" LIMIT 1");

        try (Connection conn = datastore.getConnection();
             PreparedStatement stmt = conn.prepareStatement(sql.toString())) {

            for (int i = 0; i < params.size(); i++) {
                stmt.setObject(i + 1, params.get(i));
            }

            try (ResultSet rs = stmt.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new RuntimeException("Failed to look if something existing", e);
        }
    }
}
