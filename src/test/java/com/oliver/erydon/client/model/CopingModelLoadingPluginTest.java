package com.oliver.erydon.client.model;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CopingModelLoadingPluginTest {
    @Test
    void parallelBakesCreateOneWrapperPerKeyAndReload() throws Exception {
        var wrappers = CopingModelLoadingPlugin.newWrapperCache();
        var creations = new AtomicInteger();
        Function<String, CopingBakedModel> bake = key -> {
            creations.incrementAndGet();
            // The cache never asks the wrapper to render.
            return new CopingBakedModel(null, Map.of());
        };
        int workers = 8;
        var start = new CyclicBarrier(workers);
        var results = new ArrayList<Future<CopingBakedModel>>();
        String shared = "aganite_coping_georgian/placed";
        var pool = Executors.newFixedThreadPool(workers);
        try {
            for (int i = 0; i < workers; i++) {
                String unique = "material" + i + "_coping_georgian/placed";
                results.add(pool.submit(() -> {
                    start.await(10, TimeUnit.SECONDS);
                    var model = wrappers.computeIfAbsent(shared, bake);
                    wrappers.computeIfAbsent(unique, bake);
                    return model;
                }));
            }
            for (var result : results) {
                var model = result.get(15, TimeUnit.SECONDS);
                assertSame(model, wrappers.get(shared));
            }
        } finally {
            pool.shutdownNow();
        }
        assertEquals(workers + 1, creations.get());
        assertEquals(workers + 1, wrappers.size());
        assertTrue(CopingModelLoadingPlugin.newWrapperCache().isEmpty());
    }
}
