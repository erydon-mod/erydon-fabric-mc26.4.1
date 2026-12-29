package com.oliver.erydon.compat.lithium;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.oliver.erydon.mixin.PalettedContainerSaveMixin;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.util.Annotations;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class LithiumSavePaletteTest {
    @Test
    void packHookTargetsOnlyTemporaryPaletteSizing() throws Exception {
        try (var input = PalettedContainerSaveMixin.class.getResourceAsStream("PalettedContainerSaveMixin.class")) {
            var mixin = Annotations.getInvisible(read(input), Mixin.class);
            assertTrue(Annotations.getValue(mixin, "priority", 1000) > 1000);
        }
        var hook = Arrays.stream(PalettedContainerSaveMixin.class.getDeclaredMethods())
                .filter(m -> m.isAnnotationPresent(ModifyExpressionValue.class)).findFirst().orElseThrow()
                .getAnnotation(ModifyExpressionValue.class);
        assertArrayEquals(new String[]{"pack"}, hook.method());
        assertEquals(1, hook.require());
        assertEquals(1, hook.allow());
        assertEquals(0, hook.at()[0].ordinal());
        assertEquals("Lnet/minecraft/util/BitStorage;getBits()I", hook.at()[0].target());
        try (var input = getClass().getResourceAsStream("/net/minecraft/world/level/chunk/PalettedContainer.class")) {
            // The source width sizes the transient palette. Output storage must keep its own width.
            assertEquals(List.of("bits", "palette", "size", "outputWidth"), sites(read(input)));
        }
    }

    private static List<String> sites(ClassNode owner) {
        var sites = new ArrayList<String>();
        var serializer = owner.methods.stream().filter(m -> m.name.equals("pack")).findFirst().orElseThrow();
        for (var instruction : serializer.instructions) {
            if (!(instruction instanceof MethodInsnNode call)) continue;
            switch (call.owner + "." + call.name + call.desc) {
                case "net/minecraft/util/BitStorage.getBits()I" -> sites.add("bits");
                case "net/minecraft/world/level/chunk/HashMapPalette.<init>(I)V" -> sites.add("palette");
                case "net/minecraft/world/level/chunk/Strategy.entryCount()I" -> sites.add("size");
                case "net/minecraft/world/level/chunk/Configuration.bitsInStorage()I" -> sites.add("outputWidth");
            }
        }
        return sites;
    }

    private static ClassNode read(InputStream input) throws Exception {
        var type = new ClassNode();
        new ClassReader(input).accept(type, 0);
        return type;
    }
}
