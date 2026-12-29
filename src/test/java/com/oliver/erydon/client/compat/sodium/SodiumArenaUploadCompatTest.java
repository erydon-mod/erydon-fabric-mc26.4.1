package com.oliver.erydon.client.compat.sodium;

import com.oliver.erydon.mixin.ErydonMixinPlugin;
import org.junit.jupiter.api.Test;

import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;

class SodiumArenaUploadCompatTest {
    @Test void currentSodiumDoesNotUseTheLegacyOpenGlArena() {
        assertFalse(SodiumArenaUploadCompat.supported("0.9.4+mc26.4.1"));
        assertFalse(SodiumArenaUploadCompat.supported("0.6.13+mc1.21.1"));
        assertNull(getClass().getResource("/" + SodiumArenaUploadCompat.ARENA + ".class"));
        assertNotNull(getClass().getResource("/net/caffeinemc/mods/sodium/client/gpu/arena/BufferArena.class"));
        for (String version : new String[]{"0.5.12+mc1.20.1", "0.5.13", "0.5.13+mc1.20.4", "0.6.0", "0.7.0", ""}) {
            assertFalse(SodiumArenaUploadCompat.supported(version), version);
        }
    }

    @Test void compactAndIrisStridesCountWholeVerticesWithoutByteSumOverflow() {
        for (int stride : new int[]{20, 24, 28, 32, 36, 40}) {
            assertEquals(0, SodiumArenaUploadCompat.elements(0, stride));
            assertEquals(4, SodiumArenaUploadCompat.elements(4 * stride, stride));
            // These stand-in lengths allocate no buffers. The original 2.4GB byte sum wraps negative.
            int length = (1_200_000_000 / stride) * stride;
            assertTrue(IntStream.of(length, length).sum() < 0);
            assertEquals(2L * length / stride, IntStream.of(length, length)
                    .map(bytes -> SodiumArenaUploadCompat.elements(bytes, stride)).sum());
        }
        assertThrows(IllegalArgumentException.class, () -> SodiumArenaUploadCompat.elements(80, 0));
        assertThrows(IllegalArgumentException.class, () -> SodiumArenaUploadCompat.elements(80, -40));
        assertThrows(IllegalArgumentException.class, () -> SodiumArenaUploadCompat.elements(-40, 40));
        assertThrows(IllegalArgumentException.class, () -> SodiumArenaUploadCompat.elements(81, 40));
    }

    @Test void debugBypassExcludesTheMixinBeforeOptionalModLookup() {
        String property = SodiumArenaUploadCompat.DISABLE_PROPERTY, previous = System.getProperty(property);
        try {
            System.setProperty(property, "true");
            assertFalse(new ErydonMixinPlugin().shouldApplyMixin(SodiumArenaUploadCompat.ARENA.replace('/', '.'),
                    "com.oliver.erydon.mixin.client.compat.sodium.SodiumArenaUploadMixin"));
        } finally {
            if (previous == null) System.clearProperty(property); else System.setProperty(property, previous);
        }
    }

    @Test void resourceGuardDoesNotLoadMinecraftOrSodiumClasses() throws Exception {
        String helper = SodiumArenaUploadCompat.class.getName();
        ClassLoader isolated = new ClassLoader(getClass().getClassLoader()) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                if (name.equals(helper)) {
                    synchronized (getClassLoadingLock(name)) {
                        Class<?> loaded = findLoadedClass(name);
                        if (loaded == null) try (var input = getResourceAsStream(name.replace('.', '/') + ".class")) {
                            if (input == null) throw new ClassNotFoundException(name);
                            byte[] bytes = input.readAllBytes(); loaded = defineClass(name, bytes, 0, bytes.length);
                        } catch (java.io.IOException failure) { throw new ClassNotFoundException(name, failure); }
                        if (resolve) resolveClass(loaded);
                        return loaded;
                    }
                }
                if (name.startsWith("net.minecraft.") || name.startsWith("net.fabricmc.")
                        || name.startsWith("net.caffeinemc.mods.sodium.") || name.startsWith("net.irisshaders.")) throw new ClassNotFoundException(name);
                return super.loadClass(name, resolve);
            }
        };
        assertEquals(Boolean.FALSE, Class.forName(helper, true, isolated).getMethod("supported", String.class)
                .invoke(null, "0.6.13+mc1.21.1"));
    }

}
