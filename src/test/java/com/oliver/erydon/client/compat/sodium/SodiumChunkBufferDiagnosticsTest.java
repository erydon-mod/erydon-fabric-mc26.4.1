package com.oliver.erydon.client.compat.sodium;

import com.oliver.erydon.mixin.ErydonMixinPlugin;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.*;

import static org.junit.jupiter.api.Assertions.*;

class SodiumChunkBufferDiagnosticsTest {
    @Test void currentAllocatorIsNotPatched() {
        assertFalse(SodiumChunkBufferDiagnostics.supported("0.9.4+mc26.4.1"));
        assertFalse(SodiumChunkBufferDiagnostics.supported("0.6.13+mc1.21.1"));
        for (String version : new String[]{"0.5.12+mc1.20.1", "0.5.13", "0.5.13+mc1.20.4", "0.6.0", ""}) {
            assertFalse(SodiumChunkBufferDiagnostics.supported(version), version);
        }
    }

    @Test void changedAllocatorLayoutIsExcludedBeforeMixinApplication() throws Exception {
        ClassNode type = read();
        assertTrue(type.fields.stream().anyMatch(f -> f.name.equals("buffer")
                && f.desc.equals("Ljava/lang/foreign/MemorySegment;")));
        assertFalse(SodiumChunkBufferDiagnostics.matchesAllocation(type));
    }

    @Test void actualIntegerBytesAndMathematicalBytesDistinguishOverflowWithoutAllocatingBuffers() {
        for (int stride : new int[]{20, 24, 28, 32, 36, 40}) {
            var small = SodiumChunkBufferDiagnostics.fields(4 * stride, 8 * stride, 8, stride, 4, 4);
            assertEquals(4, small.currentVertices());
            assertEquals(4, small.previousVertexCapacity());
            assertEquals(8, small.requestedVertexCapacity());
            assertEquals(8L * stride, small.mathematicalBytes());
            assertEquals(4 * stride, small.previousBufferBytes());
            assertFalse(small.integerOverflow());
        }
        // The actual Sodium int expression wraps this 2.5GiB request negative.
        int capacity = 67_108_864, bytes = capacity * 40;
        var overflow = SodiumChunkBufferDiagnostics.fields(1_342_177_280, bytes, capacity, 40, 33_554_428, 33_554_432);
        assertEquals(-1_610_612_736, overflow.requestedBytes());
        assertEquals(2_684_354_560L, overflow.mathematicalBytes());
        assertTrue(overflow.integerOverflow());
    }

    @Test void independentDebugBypassSkipsOptionalModLookup() {
        String property = SodiumChunkBufferDiagnostics.DISABLE_PROPERTY, previous = System.getProperty(property);
        try {
            System.setProperty(property, "true");
            assertFalse(new ErydonMixinPlugin().shouldApplyMixin(SodiumChunkBufferDiagnostics.BUILDER.replace('/', '.'),
                    "com.oliver.erydon.mixin.client.compat.sodium.SodiumChunkBufferAllocationMixin"));
            assertNotEquals(SodiumArenaUploadCompat.DISABLE_PROPERTY, property);
        } finally {
            if (previous == null) System.clearProperty(property); else System.setProperty(property, previous);
        }
    }

    private static ClassNode read() throws Exception {
        try (var input = SodiumChunkBufferDiagnostics.class.getClassLoader()
                .getResourceAsStream(SodiumChunkBufferDiagnostics.BUILDER + ".class")) {
            assertNotNull(input);
            var type = new ClassNode(); new ClassReader(input).accept(type, 0); return type;
        }
    }
}
