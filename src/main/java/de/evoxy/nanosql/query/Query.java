package de.evoxy.nanosql.query;

import de.evoxy.nanosql.update.UpdateOperations;

import java.util.List;
import java.util.Optional;

public interface Query<T> {
    Query<T> filter(String condition, Object value);
    Query<T> sort(String order);
    Query<T> limit(int limit);
    Query<T> offset(int offset);

    void deleteAll();

    Query<T> update(UpdateOperations<T> operations);

    List<T> asList();
    Optional<T> findFirst();
    long count();
    boolean exists();
}
