package com.oliver.erydon.client.model;

import com.google.gson.JsonParser;
import com.oliver.erydon.Erydon;
import com.oliver.erydon.block.GlazingSlopeGeometry;
import com.oliver.erydon.block.GlazingSlopeGeometry.Profile;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.model.loading.v1.PreparableModelLoadingPlugin;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

/** Restricted to the twelve pitched framed glazing blocks; other slope families keep their own loaders. */
public final class GlazingSlopeModelLoadingPlugin implements PreparableModelLoadingPlugin<Map<Profile, GlazingSlopeGeometry.Template>> {
    private record Material(Profile profile, String finish) { }
    private static final Map<String, Material> MATERIALS = materials();
    static boolean hasModel(String path) { return MATERIALS.containsKey(path); }

    private static Map<String, Material> materials() {
        Map<String, Material> materials = new HashMap<>();
        for (String finish : new String[]{"tinted", "silver", "crystal", "bronze"}) {
            String prefix = "glazing_framed_" + finish;
            materials.put(prefix + "_slope", new Material(Profile.STANDARD, finish));
            materials.put(prefix + "_shallow_slope_lower", new Material(Profile.SHALLOW_LOWER, finish));
            materials.put(prefix + "_shallow_slope_upper", new Material(Profile.SHALLOW_UPPER, finish));
        }
        return Map.copyOf(materials);
    }

    public static CompletableFuture<Map<Profile, GlazingSlopeGeometry.Template>> load(ResourceManager resources, Executor executor) {
        return CompletableFuture.supplyAsync(() -> {
            Map<Profile, GlazingSlopeGeometry.Template> templates = new EnumMap<>(Profile.class);
            for (Profile profile : Profile.values()) {
                String path = switch (profile) {
                    case STANDARD -> "slope/glazing_framed_slope";
                    case SHALLOW_LOWER -> "shallow_slope/glazing_slope_shallow_lower_straight";
                    case SHALLOW_UPPER -> "shallow_slope/glazing_slope_shallow_upper_straight";
                };
                Identifier id = Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "models/block/glazing/" + path + ".json");
                try (var reader = resources.getResource(id).orElseThrow(() -> new IOException("Missing glazing parent: " + id)).openAsReader()) {
                    templates.put(profile, GlazingSlopeGeometry.parse(JsonParser.parseReader(reader).getAsJsonObject()));
                } catch (IOException | RuntimeException exception) {
                    throw new IllegalStateException("Cannot load glazing parent " + id, exception);
                }
            }
            return Map.copyOf(templates);
        }, executor);
    }

    @Override public void initialize(Map<Profile, GlazingSlopeGeometry.Template> templates, ModelLoadingPlugin.Context context) {
        Map<String, GlazingSlopeBakedModel> wrappers = new HashMap<>();
        context.modifyBlockModelAfterBake().register((nativeModel, modification) -> {
            if (!BlockModelId.owned(modification.state())) return nativeModel;
            ErydonModel model = ErydonModel.of(nativeModel);
            BlockModelId id = BlockModelId.of(modification.state());
            if (model == null || id == null
                    || !Erydon.MOD_ID.equals(id.id().getNamespace())) return model;
            Material material = MATERIALS.get(id.id().getPath());
            if (material == null) return model;
            String key = id.id().getPath() + ("inventory".equals(id.variant()) ? "/item" : "/placed");
            return wrappers.computeIfAbsent(key, ignored -> new GlazingSlopeBakedModel(model, material.profile, templates.get(material.profile),
                    modification.baker().materials().get(new net.minecraft.client.resources.model.sprite.Material(Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "block/glazing_" + material.finish)), id.id()::toString).sprite(),
                    modification.baker().materials().get(new net.minecraft.client.resources.model.sprite.Material(Identifier.fromNamespaceAndPath(Erydon.MOD_ID, "block/lead_black")), id.id()::toString).sprite()));
        });
    }
}
