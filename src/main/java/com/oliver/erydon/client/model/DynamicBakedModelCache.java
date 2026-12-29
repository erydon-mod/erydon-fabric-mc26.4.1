package com.oliver.erydon.client.model;

import net.minecraft.resources.Identifier;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

public final class DynamicBakedModelCache {
    private static final String INVENTORY_VARIANT = "inventory";

    private final Map<Identifier, ErydonModel> blockStateModels = new ConcurrentHashMap<>();

    ErydonModel wrap(BlockModelId id, ErydonModel model, Function<ErydonModel, ErydonModel> factory) {
        return wrap(id, model, factory, null);
    }

    ErydonModel wrap(BlockModelId id,
                    ErydonModel model,
                    Function<ErydonModel, ErydonModel> factory,
                    WrapObserver observer) {
        if (INVENTORY_VARIANT.equals(id.variant())) {
            long startedNanos = System.nanoTime();
            ErydonModel created = factory.apply(model);
            if (observer != null) {
                observer.created(elapsedNanos(startedNanos));
            }
            return created;
        }

        Identifier key = id.id();
        ErydonModel cached = blockStateModels.get(key);
        if (cached != null) {
            if (observer != null) {
                observer.reused(0L);
            }
            return cached;
        }

        long startedNanos = System.nanoTime();
        ErydonModel created = factory.apply(model);
        long elapsedNanos = elapsedNanos(startedNanos);
        ErydonModel existing = blockStateModels.putIfAbsent(key, created);
        if (existing != null) {
            if (observer != null) {
                observer.reused(elapsedNanos);
            }
            return existing;
        }

        if (observer != null) {
            observer.created(elapsedNanos);
        }
        return created;
    }

    private static long elapsedNanos(long startedNanos) {
        return System.nanoTime() - startedNanos;
    }

    public interface WrapObserver {
        void created();

        void reused();

        default void created(long durationNanos) {
            created();
        }

        default void reused(long durationNanos) {
            reused();
        }
    }
}
