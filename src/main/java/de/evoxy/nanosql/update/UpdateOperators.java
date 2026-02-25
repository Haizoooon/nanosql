package de.evoxy.nanosql.update;

public class UpdateOperators {

    public static <T> UpdateOperations<T> set(String field, Object value) {
        return new UpdateOperations<T>().set(field, value);
    }

    public static <T> UpdateOperations<T> inc(String field, Number amount) {
        return new UpdateOperations<T>().inc(field, amount);
    }

    public static <T> UpdateOperations<T> dec(String field, Number amount) {
        return new UpdateOperations<T>().dec(field, amount);
    }

    public static <T> UpdateOperations<T> unset(String field) {
        return new UpdateOperations<T>().unset(field);
    }
}
