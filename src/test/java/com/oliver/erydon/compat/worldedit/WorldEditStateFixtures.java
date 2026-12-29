package com.oliver.erydon.compat.worldedit;

import com.google.common.collect.ImmutableMap;
import com.google.common.collect.ImmutableTable;
import com.google.common.collect.Table;
import com.sk89q.worldedit.registry.state.BooleanProperty;
import com.sk89q.worldedit.registry.state.EnumProperty;
import com.sk89q.worldedit.registry.state.IntegerProperty;
import com.sk89q.worldedit.registry.state.Property;
import com.sk89q.worldedit.world.block.BlockState;
import com.sk89q.worldedit.world.block.BlockType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Real WorldEdit states, without querying its platform or generating Minecraft registries. */
public final class WorldEditStateFixtures {
    public record Fixture(BlockType type, List<Property<?>> properties,
                          ImmutableMap<Map<Property<?>, Object>, BlockState> states) { }

    public static List<Fixture> representative() {
        return List.of(
                create("minecraft:compact_probe_stairs", List.of(
                        new EnumProperty("facing", List.of("north", "south", "west", "east")),
                        new EnumProperty("half", List.of("bottom", "top")),
                        new EnumProperty("shape", List.of("straight", "inner_left", "inner_right", "outer_left", "outer_right")),
                        new BooleanProperty("waterlogged", List.of(false, true)))),
                create("erydon:compact_probe_arch", List.of(
                        new EnumProperty("style", List.of("roman", "gothic", "modern")),
                        new IntegerProperty("part", List.of(0, 1, 2, 3)),
                        new EnumProperty("facing", List.of("north", "south", "west", "east")),
                        new BooleanProperty("waterlogged", List.of(false, true)))));
    }

    public static Fixture create(String id, List<Property<?>> properties) {
        var byName = properties.stream().collect(ImmutableMap.toImmutableMap(Property::name, p -> p));
        // Keep the platform out of this fixture, but let WorldEdit construct and index every state.
        BlockType type = new BlockType(id) {
            @Override
            public Map<String, ? extends Property<?>> getPropertyMap() { return byName; }
        };
        ImmutableMap.Builder<Map<Property<?>, Object>, BlockState> states = ImmutableMap.builder();
        for (BlockState state : type.getAllStates()) states.put(state.getStates(), state);
        return new Fixture(type, properties, states.buildOrThrow());
    }

    /** The original 7.3.8 populate algorithm, including its identity-based current-value exclusion. */
    public static Table<Property<?>, Object, BlockState> original(
            Map<Map<Property<?>, Object>, BlockState> states, BlockState current) {
        return original(states, current.getStates());
    }

    public static Table<Property<?>, Object, BlockState> original(
            Map<Map<Property<?>, Object>, BlockState> states, Map<Property<?>, Object> currentValues) {
        ImmutableTable.Builder<Property<?>, Object, BlockState> result = ImmutableTable.builder();
        for (var entry : currentValues.entrySet()) {
            for (Object value : entry.getKey().values()) {
                if (value != entry.getValue()) {
                    ImmutableMap.Builder<Property<?>, Object> changed = ImmutableMap.builder();
                    for (var existing : currentValues.entrySet()) {
                        changed.put(existing.getKey(), existing.getKey().equals(entry.getKey())
                                ? value : existing.getValue());
                    }
                    BlockState target = states.get(changed.build());
                    if (target != null) {
                        result.put(entry.getKey(), value, target);
                    }
                }
            }
        }
        return result.build();
    }

    public static Map<Map<Property<?>, Object>, BlockState> sparse(Fixture fixture) {
        var entries = new ArrayList<>(fixture.states.entrySet());
        ImmutableMap.Builder<Map<Property<?>, Object>, BlockState> result = ImmutableMap.builder();
        for (int i = 0; i < entries.size() - 1; i++) {
            result.put(entries.get(i));
        }
        return result.build();
    }
}
