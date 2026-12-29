package com.oliver.erydon.compat.worldedit;

import com.sk89q.worldedit.registry.state.Property;
import net.fabricmc.loader.api.entrypoint.PreLaunchEntrypoint;

/** Proves native indexed transitions and the optional WorldEdit transform hook before opening a game window. */
public final class WorldEditCompactStateLaunchProbe implements PreLaunchEntrypoint {
    @Override
    public void onPreLaunch() {
        try {
            int cases = 0;
            for (var fixture : WorldEditStateFixtures.representative()) {
                for (var state : fixture.states().values()) {
                    var expected = WorldEditStateFixtures.original(fixture.states(), state);
                    for (Property<?> property : fixture.properties()) {
                        for (Object value : property.values()) {
                            Object target = expected.get(property, value);
                            if (state.with(cast(property), value) != (target == null ? state : target)) {
                                throw new AssertionError("WorldEdit with() changed canonical target");
                            }
                            cases++;
                        }
                    }
                }
            }
            CorniceAssemblyWorldEditLaunchChecks.run();
            System.out.println("ERYDON_WORLDEDIT_COMPACT_OK: native indexed transitions=" + cases);
            System.exit(0);
        } catch (Throwable failure) {
            failure.printStackTrace();
            System.exit(1);
        }
    }

    @SuppressWarnings("unchecked")
    private static Property<Object> cast(Property<?> property) { return (Property<Object>) property; }
}
