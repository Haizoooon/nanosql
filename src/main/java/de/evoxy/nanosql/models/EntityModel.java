package de.evoxy.nanosql.models;

import de.evoxy.nanosql.annotations.Column;
import de.evoxy.nanosql.annotations.Id;
import de.evoxy.nanosql.annotations.Table;

import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;

public class EntityModel<T> {

    private final Class<T> clazz;
    private final String tableName;
    private Field idField;

    private final Map<String, Field> columnMapping = new HashMap<>();
    private final Map<Field, String> fieldToColumn = new HashMap<>();

    public EntityModel(Class<T> clazz) {
        this.clazz = clazz;

        if (clazz.isAnnotationPresent(Table.class)) {
            String name = clazz.getAnnotation(Table.class).name();
            this.tableName = name.isEmpty() ? clazz.getSimpleName().toLowerCase() : name;
        } else {
            this.tableName = clazz.getSimpleName().toLowerCase();
        }

        for (Field field : clazz.getDeclaredFields()) {
            field.setAccessible(true);

            String columnName;
            if (field.isAnnotationPresent(Column.class)) {
                String name = field.getAnnotation(Column.class).name();
                columnName = name.isEmpty() ? field.getName() : name;
            } else {
                columnName = field.getName();
            }

            columnMapping.put(columnName, field);
            fieldToColumn.put(field, columnName);

            if (field.isAnnotationPresent(Id.class)) {
                this.idField = field;
            }
        }
    }

    public String getColumnName(Field field) { return fieldToColumn.get(field); }
    public String getTableName() { return tableName; }
    public Field getIdField() { return idField; }
    public Map<String, Field> getColumnMapping() { return columnMapping; }
}
