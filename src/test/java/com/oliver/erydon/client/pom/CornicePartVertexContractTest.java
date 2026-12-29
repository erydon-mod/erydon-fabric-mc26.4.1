package com.oliver.erydon.client.pom;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.LdcInsnNode;

import static org.junit.jupiter.api.Assertions.*;

class CornicePartVertexContractTest {
    @Test void currentPerVertexContextExcludesLegacyInstanceHolder() throws Exception {
        var encoder = InlaySubstrateVertexFormat.read(InlaySubstrateVertexFormat.ENCODER);
        assertTrue(encoder.methods.stream().anyMatch(method -> method.name.equals("packBlockId")
                && method.desc.endsWith("/ChunkVertexExtension;)I")));
        assertFalse(encoder.fields.stream().anyMatch(field -> field.name.equals("contextHolder")));
        assertFalse(InlaySubstrateVertexFormat.matchesEncoder(encoder),
                "A matching write method must not enable a mixin whose mandatory shadow field is missing");
        encoder.fields.add(new org.objectweb.asm.tree.FieldNode(Opcodes.ACC_PRIVATE,
                "contextHolder", "Ljava/lang/Object;", null, null));
        assertFalse(InlaySubstrateVertexFormat.matchesEncoder(encoder), "A changed shadow descriptor must disable the optional hook");
    }

    @Test void optionalAccessorRequiresTheExactInstanceStateMap() throws Exception {
        var context = InlaySubstrateVertexFormat.read(InlaySubstrateVertexFormat.CONTEXT);
        assertTrue(InlaySubstrateVertexFormat.matchesContextStateMap(context));
        assertTrue(context.fields.removeIf(field -> field.name.equals("blockStateIds")));
        assertFalse(InlaySubstrateVertexFormat.matchesContextStateMap(context));
        context = InlaySubstrateVertexFormat.read(InlaySubstrateVertexFormat.CONTEXT);
        context.fields.stream().filter(field -> field.name.equals("blockStateIds")).findFirst().orElseThrow().desc = "Ljava/util/Map;";
        assertFalse(InlaySubstrateVertexFormat.matchesContextStateMap(context));
        context = InlaySubstrateVertexFormat.read(InlaySubstrateVertexFormat.CONTEXT);
        context.fields.stream().filter(field -> field.name.equals("blockStateIds")).findFirst().orElseThrow().access |= Opcodes.ACC_STATIC;
        assertFalse(InlaySubstrateVertexFormat.matchesContextStateMap(context));
    }

    @Test void startupGuardReadsBytecodeWithoutLoadingMinecraftOrOptionalRendererTypes() throws Exception {
        String helper = InlaySubstrateVertexFormat.class.getName();
        ClassLoader isolated = new ClassLoader(InlaySubstrateVertexFormat.class.getClassLoader()) {
            @Override protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
                synchronized (getClassLoadingLock(name)) {
                    if (name.equals(helper)) {
                        Class<?> loaded = findLoadedClass(name);
                        if (loaded == null) {
                            try (var stream = getResourceAsStream(name.replace('.', '/') + ".class")) {
                                if (stream == null) throw new ClassNotFoundException(name);
                                byte[] bytes = stream.readAllBytes();
                                loaded = defineClass(name, bytes, 0, bytes.length);
                            } catch (java.io.IOException exception) { throw new ClassNotFoundException(name, exception); }
                        }
                        if (resolve) resolveClass(loaded);
                        return loaded;
                    }
                    if (name.startsWith("net.minecraft.") || name.startsWith("net.fabricmc.")
                            || name.startsWith("net.irisshaders.")
                            || name.startsWith("net.caffeinemc.mods.sodium.") || name.startsWith("it.unimi.dsi.fastutil.")) {
                        throw new ClassNotFoundException("Startup guard attempted to load " + name);
                    }
                    return super.loadClass(name, resolve);
                }
            }
        };
        Class<?> earlyGuard = Class.forName(helper, true, isolated);
        assertNotSame(InlaySubstrateVertexFormat.class, earlyGuard);
        assertEquals(Boolean.FALSE, earlyGuard.getMethod("supported").invoke(null),
                "The guard must reject the new layout without loading Minecraft or renderer types");
    }

    @Test void partLuminanceWritesRequireTheExactPinnedByteOffset() throws Exception {
        var encoder = InlaySubstrateVertexFormat.read(InlaySubstrateVertexFormat.ENCODER);
        assertFalse(InlaySubstrateVertexFormat.matchesEncoder(encoder));
        int changed = 0;
        int emissionReads = 0;
        for (var method : encoder.methods) if (method.name.equals("write")) {
            for (var instruction : method.instructions) {
                if (instruction instanceof org.objectweb.asm.tree.MethodInsnNode call
                        && call.owner.endsWith("/ChunkVertexExtension") && call.name.equals("getBlockEmission")) {
                    emissionReads++;
                }
                if (instruction instanceof LdcInsnNode value && Long.valueOf(3).equals(value.cst)) {
                    value.cst = 2L;
                    changed++;
                }
            }
        }
        assertEquals(1, emissionReads);
        assertEquals(1, changed);
        assertFalse(InlaySubstrateVertexFormat.matchesEncoder(encoder),
                "An encoder with a moved luminance byte must disable shared-cell part transport");
    }
}
