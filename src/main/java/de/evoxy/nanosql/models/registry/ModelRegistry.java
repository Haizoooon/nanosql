package de.evoxy.nanosql.models.registry;

import de.evoxy.nanosql.models.EntityModel;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public class ModelRegistry {

    private static final Map<Class<?>, EntityModel<?>> cache = new ConcurrentHashMap<>();

    @SuppressWarnings("unchecked")
    public static <T> EntityModel<T> getModel(Class<T> clazz) {
        return (EntityModel<T>) cache.computeIfAbsent(clazz, EntityModel::new);
    }

}
