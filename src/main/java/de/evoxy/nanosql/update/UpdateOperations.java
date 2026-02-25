package de.evoxy.nanosql.update;

import java.util.LinkedHashMap;
import java.util.Map;

public class UpdateOperations<T> {

    private final Map<String, UpdateEntry> updates = new LinkedHashMap<>();

    public static class UpdateEntry {
        public enum Type { SET, INC, DEC }
        public Type type;
        public Object value;

        UpdateEntry(Type type, Object value) {
            this.type = type;
            this.value = value;
        }
    }

    public UpdateOperations<T> set(String field, Object value) {
        updates.put(field, new UpdateEntry(UpdateEntry.Type.SET, value));
        return this;
    }

    public UpdateOperations<T> inc(String field, Number amount) {
        updates.put(field, new UpdateEntry(UpdateEntry.Type.INC, amount));
        return this;
    }

    public UpdateOperations<T> dec(String field, Number amount){
        updates.put(field, new UpdateEntry(UpdateEntry.Type.DEC, amount));
        return this;
    }

    public UpdateOperations<T> unset(String field) {
        updates.put(field, new UpdateEntry(UpdateEntry.Type.SET, null));
        return this;
    }

    public Map<String, UpdateEntry> getUpdates() {
        return updates;
    }
}
