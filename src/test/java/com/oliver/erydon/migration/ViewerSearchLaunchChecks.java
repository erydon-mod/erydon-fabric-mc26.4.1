package com.oliver.erydon.migration;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.oliver.erydon.item.ErydonBlockCategories;
import com.oliver.erydon.item.ErydonItemOrdering;
import net.minecraft.world.item.ItemStack;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Component;
import net.minecraft.locale.Language;

import java.io.InputStreamReader;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/** Real optional-viewer plugin registration and alias storage, without a GUI. */
public final class ViewerSearchLaunchChecks {
    private ViewerSearchLaunchChecks() { }

    public static void run() throws Exception {
        com.oliver.erydon.item.ItemOrderingLaunchChecks.run();
        List<ItemStack> stacks = ErydonItemOrdering.orderedBlockStacks();
        require(stacks.size() == 149+135, "Incomplete viewer block/item fixture: " + stacks.size());
        require(stacks.stream().filter(stack -> ErydonItemOrdering.path(stack).endsWith("_coping_georgian_grand")).count()==135,
                "Viewer fixture must retain all Grand materials and finishes");
        require(stacks.stream().filter(stack -> ErydonBlockCategories.isStandardFinish(ErydonItemOrdering.path(stack))).count() == 41+27,
                "Viewer fixture must include both sets of 27 standard copings, 9 plain shapes, 4 cornices and 1 cover");
        Language original = Language.getInstance();
        try {
            for (String locale : List.of("en_us", "de_de", "es_es", "fr_fr", "ja_jp")) {
                JsonObject language = resource("/assets/erydon/lang/" + locale + ".json");
                Language.inject(language(language));
                com.oliver.erydon.compat.rei.ReiRegistrationLaunchChecks.run();
                List<String> terms = List.of("polished", "honed", "mirror");
                List<String> localized = List.of(language.get("search.erydon.standard_finish").getAsString().split(" "));
                checkJei(stacks, terms, localized);
            }
        } finally {
            Language.inject(original);
        }
        System.out.println("ERYDON_VIEWER_ALIASES_OK: JEI alias manager and REI registration; 284 placed-item fixtures, 68 standard, 5 languages; Grand/large coping aliases covered");
    }

    private static void checkJei(List<ItemStack> stacks, List<String> terms, List<String> localized) throws Exception {
        Class<?> type = Class.forName("mezz.jei.api.ingredients.IIngredientType");
        Class<?> helperType = Class.forName("mezz.jei.api.ingredients.IIngredientHelper");
        Class<?> rendererType = Class.forName("mezz.jei.api.ingredients.IIngredientRenderer");
        Class<?> typedType = Class.forName("mezz.jei.api.ingredients.ITypedIngredient");
        Class<?> registrationType = Class.forName("mezz.jei.api.registration.IIngredientAliasRegistration");
        Object itemType = Class.forName("mezz.jei.api.constants.VanillaTypes").getField("ITEM_STACK").get(null);
        Object helper = proxy(helperType, (self, method, args) -> switch (method.getName()) {
            case "getIngredientType" -> itemType;
            case "getUid", "getGroupingUid", "getErrorInfo" -> "erydon:" + ErydonItemOrdering.path((ItemStack)
                    (typedType.isInstance(args[0]) ? typedType.getMethod("getIngredient").invoke(args[0]) : args[0]));
            case "isValidIngredient" -> !((ItemStack) args[0]).isEmpty();
            case "getDisplayName" -> ((ItemStack) args[0]).getHoverName().getString();
            default -> method.isDefault() ? InvocationHandler.invokeDefault(self, method, args) : null;
        });
        Object renderer = proxy(rendererType, (self, method, args) -> switch (method.getName()) {
            case "getWidth", "getHeight" -> 16;
            default -> method.isDefault() ? InvocationHandler.invokeDefault(self, method, args) : null;
        });
        Class<?> builderType = Class.forName("mezz.jei.library.load.registration.IngredientManagerBuilder");
        Object builder = builderType.getConstructor(
                Class.forName("mezz.jei.library.ingredients.subtypes.SubtypeManager"),
                Class.forName("mezz.jei.api.helpers.IColorHelper"), net.minecraft.util.context.ContextMap.class)
                .newInstance(null, null, net.minecraft.util.context.ContextMap.EMPTY);
        builderType.getMethod("register", type, Collection.class, helperType, rendererType, com.mojang.serialization.Codec.class)
                .invoke(builder, itemType, stacks, helper, renderer, ItemStack.CODEC);
        Class<?> pluginType = Class.forName("com.oliver.erydon.compat.jei.ErydonJeiPlugin");
        // JEI discovers its CLASS-retained annotation from bytecode, not reflection.
        boolean[] annotated = {false};
        try (var bytecode = pluginType.getResourceAsStream("ErydonJeiPlugin.class")) {
            require(bytecode != null, "Missing JEI plugin bytecode");
            new org.objectweb.asm.ClassReader(bytecode).accept(new org.objectweb.asm.ClassVisitor(org.objectweb.asm.Opcodes.ASM9) {
                @Override public org.objectweb.asm.AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                    if (descriptor.equals("Lmezz/jei/api/JeiPlugin;")) annotated[0] = true;
                    return null;
                }
            }, org.objectweb.asm.ClassReader.SKIP_CODE | org.objectweb.asm.ClassReader.SKIP_DEBUG | org.objectweb.asm.ClassReader.SKIP_FRAMES);
        }
        require(annotated[0], "JEI plugin discovery annotation is missing");
        pluginType.getMethod("registerIngredientAliases", registrationType).invoke(pluginType.getConstructor().newInstance(), builder);
        Object manager = builderType.getMethod("build").invoke(builder);
        Class<?> managerType = Class.forName("mezz.jei.api.runtime.IIngredientManager");
        for (ItemStack stack : stacks) {
            Object typed = ((java.util.Optional<?>) managerType.getMethod("createTypedIngredient", type, Object.class)
                    .invoke(manager, itemType, stack)).orElseThrow();
            @SuppressWarnings("unchecked")
            Collection<String> aliases = (Collection<String>) managerType.getMethod("getIngredientAliases", typedType).invoke(manager, typed);
            checkAliases("JEI", stack, aliases, terms, localized);
        }
    }

    private static void checkAliases(String viewer, ItemStack stack, Collection<String> aliases,
                                     List<String> terms, List<String> localized) {
        String path = ErydonItemOrdering.path(stack);
        boolean standard = ErydonBlockCategories.isStandardFinish(path);
        for (String term : terms) require(aliases.contains(term) == standard, "Wrong " + viewer + " alias: " + path + " / " + term);
        String indexed = String.join(" ", aliases).toLowerCase(Locale.ROOT);
        for (String term : localized) require(indexed.contains(term) == standard, "Wrong localized " + viewer + " alias: " + path + " / " + term);
        require(aliases.containsAll(ErydonBlockCategories.searchTerms(path)), viewer + " lost existing search vocabulary: " + path);
        for(String term:List.of("grand coping","large coping","large wall cap")) require(aliases.contains(term)==path.endsWith("_coping_georgian_grand"),
                "Wrong "+viewer+" Grand/large family alias: "+path+" / "+term);
    }

    private static Object proxy(Class<?> type, InvocationHandler handler) {
        return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, handler);
    }

    private static Language language(JsonObject entries) {
        return new Language() {
            @Override public String getOrDefault(String key, String fallback) { return entries.has(key) ? entries.get(key).getAsString() : fallback; }
            @Override public boolean has(String key) { return entries.has(key); }
            @Override public boolean isDefaultRightToLeft() { return false; }
            @Override public FormattedCharSequence getVisualOrder(FormattedText text) { return FormattedCharSequence.EMPTY; }
        };
    }

    private static JsonObject resource(String path) throws Exception {
        try (var stream = ViewerSearchLaunchChecks.class.getResourceAsStream(path)) {
            require(stream != null, "Missing viewer-test resource: " + path);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static void require(boolean condition, String message) { if (!condition) throw new AssertionError(message); }
}
