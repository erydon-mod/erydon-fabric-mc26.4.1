package com.oliver.erydon.client.model;

import com.google.gson.stream.JsonReader;
import com.oliver.erydon.util.ErydonIdNaming;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.renderer.block.dispatch.ModelState;
import net.minecraft.client.resources.model.UnbakedModel;
import net.minecraft.client.resources.model.cuboid.CuboidModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class RawModelParentCompatibilityTest {
    private static final Path ASSETS = Path.of("src/main/resources/assets");
    private static final Map<Identifier, SourceModel> SOURCES = new LinkedHashMap<>();
    private static Method rawComponentFrom;
    private static Field rawTexture;

    @BeforeAll
    static void indexModelParents() throws Exception {
        Class<?> component = Class.forName(ErydonRawModelLoadingPlugin.class.getName() + "$RawComponent");
        rawComponentFrom = component.getDeclaredMethod("from", Identifier.class);
        rawTexture = component.getDeclaredField("textureId");
        rawComponentFrom.setAccessible(true);
        rawTexture.setAccessible(true);
        try (var namespaces = Files.list(ASSETS)) {
            for (Path namespace : namespaces.filter(Files::isDirectory).sorted().toList()) {
                Path models = namespace.resolve("models");
                if (!Files.isDirectory(models)) continue;
                try (var paths = Files.walk(models)) {
                    for (Path path : paths.filter(p -> p.toString().endsWith(".json")).sorted().toList()) {
                        String relative = models.relativize(path).toString().replace('\\', '/');
                        Identifier id = Identifier.fromNamespaceAndPath(namespace.getFileName().toString(),
                                relative.substring(0, relative.length() - ".json".length()));
                        SOURCES.put(id, new SourceModel(path, readParent(path)));
                    }
                }
            }
        }
        assertFalse(SOURCES.isEmpty(), "No source models were inspected");
    }

    @Test
    void noSourceJsonParentChainInheritsARawComponent() throws Exception {
        List<String> incompatible = new ArrayList<>();
        for (var entry : SOURCES.entrySet()) {
            Identifier parent = entry.getValue().parent();
            if (parent != null && rawComponentFrom.invoke(null, parent) != null) {
                incompatible.add(entry.getKey() + " -> " + parent);
            }
        }
        // Checking every source edge also covers transitive chains without
        // repeatedly opening their common ancestors or parsing their geometry.
        assertTrue(incompatible.isEmpty(), () -> incompatible.size()
                + " JSON models inherit non-JSON raw components: "
                + String.join(", ", incompatible.stream().limit(8).toList()));
    }

    @Test
    void rejectMaterialRawIconAsParentBeforeBaking() {
        var id = Identifier.parse("erydon:block/arch/georgian/aganite_arch_georgian_icon");
        assertThrows(IllegalStateException.class, () -> new ParentResolver().resolve(id));
    }

    @TestFactory
    Stream<DynamicTest> archItemsResolveVanillaParentsMaterialAndInheritedDisplay() {
        List<Identifier> items = SOURCES.keySet().stream()
                .filter(id -> id.getNamespace().equals("erydon") && id.getPath().startsWith("item/"))
                .filter(id -> id.getPath().endsWith("_arch_georgian")
                        || id.getPath().endsWith("_arch_romanesque"))
                .toList();
        assertEquals(162, items.stream().filter(id -> id.getPath().endsWith("_arch_georgian")).count());
        assertEquals(162, items.stream().filter(id -> id.getPath().endsWith("_arch_romanesque")).count());
        return items.stream().map(id -> DynamicTest.dynamicTest(id.toString(), () -> verifyArchItem(id)));
    }

    private static void verifyArchItem(Identifier itemId) throws Exception {
        String block = itemId.getPath().substring("item/".length());
        boolean georgian = block.endsWith("_arch_georgian");
        String style = georgian ? "georgian" : "romanesque";
        Identifier rawIcon = georgian ? ArchGeorgianBakedModel.modelId(block, "icon")
                : ArchRomanesqueBakedModel.modelId(block, "icon");
        Object component = rawComponentFrom.invoke(null, rawIcon);
        assertNotNull(component, "Material icon must remain on the raw rendering path: " + rawIcon);
        String plainBlock = ErydonIdNaming.withoutAged(block);
        String material = plainBlock.substring(0, plainBlock.length() - ("_arch_" + style).length());
        Identifier texture = Identifier.fromNamespaceAndPath("erydon", "block/" + material + "_block"
                + (ErydonIdNaming.isAged(block) ? "_aged" : ""));
        assertEquals(texture, rawTexture.get(component), rawIcon.toString());

        ParentResolver resolver = new ParentResolver();
        var item = resolver.resolve(itemId);
        var slots = item.getTopTextureSlots();
        assertEquals(texture, slots.getMaterial("stone").sprite(), itemId.toString());
        assertEquals(texture, slots.getMaterial("particle").sprite(), itemId.toString());
        var anchor = resolver.resolve(Identifier.fromNamespaceAndPath("erydon", "block/arch/" + style + "/arch_" + style + "_icon"));
        assertNotEquals(net.minecraft.client.resources.model.cuboid.ItemTransform.NO_TRANSFORM,
                anchor.getTopTransforms().gui(), "Icon anchor must retain authored display settings");
        for (ItemDisplayContext mode : ItemDisplayContext.values()) {
            assertEquals(anchor.getTopTransforms().getTransform(mode), item.getTopTransforms().getTransform(mode),
                    itemId + " display " + mode);
        }
    }

    private static Identifier readParent(Path path) throws IOException {
        try (JsonReader reader = new JsonReader(Files.newBufferedReader(path))) {
            reader.beginObject();
            while (reader.hasNext()) {
                if (reader.nextName().equals("parent")) return Identifier.parse(reader.nextString());
                reader.skipValue();
            }
            return null;
        }
    }

    private record SourceModel(Path path, Identifier parent) { }

    private static final class ParentResolver {
        private final Map<Identifier, CuboidModel> models = new HashMap<>();

        private net.minecraft.client.resources.model.ResolvedModel resolve(Identifier id) {
            try {
                if (rawComponentFrom.invoke(null, id) != null) throw new IllegalStateException("Raw component parent " + id);
            } catch (ReflectiveOperationException exception) {
                throw new AssertionError("Could not inspect raw component " + id, exception);
            }
            CuboidModel model = json(id);
            var parent = model.parent() == null ? null : resolve(model.parent());
            return new net.minecraft.client.resources.model.ResolvedModel() {
                @Override public UnbakedModel wrapped() { return model; }
                @Override public net.minecraft.client.resources.model.ResolvedModel parent() { return parent; }
                @Override public String debugName() { return id.toString(); }
            };
        }

        private CuboidModel json(Identifier id) {
            return models.computeIfAbsent(id, key -> {
                SourceModel source = SOURCES.get(key);
                try {
                    CuboidModel model;
                    if (source != null) {
                        try (var reader = Files.newBufferedReader(source.path())) {
                            model = CuboidModel.fromStream(reader);
                        }
                    } else {
                        String resource = "assets/" + key.getNamespace() + "/models/" + key.getPath() + ".json";
                        var stream = RawModelParentCompatibilityTest.class.getClassLoader().getResourceAsStream(resource);
                        assertNotNull(stream, "Missing inherited model " + key);
                        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
                            model = CuboidModel.fromStream(reader);
                        }
                    }
                    return model;
                } catch (IOException exception) {
                    throw new UncheckedIOException(exception);
                }
            });
        }
    }
}
