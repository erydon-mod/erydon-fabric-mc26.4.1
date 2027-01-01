package com.oliver.erydon.command;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.ArgumentCommandNode;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.commands.suggestions.CustomSuggestion;
import net.minecraft.commands.suggestions.ServerOnlyCustomSuggestion;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.server.permissions.PermissionSet;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ErydonSwapOverlayTest {
    private static SuggestionContext operator;

    @BeforeAll
    static void prepareSuggestionContext() throws Exception {
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        // Server-only callbacks require a non-null server. None of these completions
        // reads a world, so use an unstarted fixture with no files or network.
        var field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        field.setAccessible(true);
        var server = ((sun.misc.Unsafe) field.get(null))
                .allocateInstance(net.minecraft.server.dedicated.DedicatedServer.class);
        operator = (SuggestionContext) java.lang.reflect.Proxy.newProxyInstance(
                SuggestionContext.class.getClassLoader(), new Class<?>[]{SuggestionContext.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "server" -> server;
                    case "permissions" -> PermissionSet.ALL_PERMISSIONS;
                    case "enabledFeatures" -> net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS;
                    default -> throw new AssertionError("Unexpected suggestion dependency: " + method);
                });
    }

    @Test
    void everySwapAndShowcaseCompletionCanBeConvertedForTheClient() throws Exception {
        var dispatcher = dispatcher();
        dispatcher.register(ErydonShowcaseCommand.createCommand());
        var root = dispatcher.getRoot();
        assertEquals(18, countServerSuggestions(root.getChild("swap")));
        assertEquals(1 + ErydonBlockTypeShowcase.Style.values().length,
                countServerSuggestions(root.getChild("showcase")));
        assertTrue(suggestions(dispatcher, "showcase texture ").isEmpty());
    }

    private static int countServerSuggestions(CommandNode<CommandSourceStack> node) {
        int count = 0;
        if (node instanceof ArgumentCommandNode<?, ?> argument && argument.getCustomSuggestions() != null) {
            var suggestion = CustomSuggestion.unwrapOrThrow(argument.getCustomSuggestions());
            assertInstanceOf(ServerOnlyCustomSuggestion.class, suggestion);
            assertNotNull(suggestion.serializable());
            count++;
        }
        for (var child : node.getChildren()) count += countServerSuggestions(child);
        return count;
    }

    @Test
    void everyOverlayInTheSourceInventorySwapsBothWaysWithoutChangingMaterialMotifOrShape() throws Exception {
        Set<Identifier> ids = inventory();
        var bronzeToSilver = ErydonSwapCommand.resolveOverlayPlan("bronze", "silver");
        var silverToBronze = ErydonSwapCommand.resolveOverlayPlan("Silver", "Bronze");
        int overlays = 0;
        for (Identifier id : ids) {
            boolean bronze = id.getPath().matches(".+_(trim|guilloche|quatrefoil|rosette)_bronze_.+");
            boolean silver = id.getPath().matches(".+_(trim|guilloche|quatrefoil|rosette)_silver_.+");
            if (id.getNamespace().equals("erydon")) {
                bronze |= id.getPath().equals("cover_bronze");
                silver |= id.getPath().equals("cover_silver");
            }
            var forward = bronze ? bronzeToSilver : silverToBronze;
            var reverse = bronze ? silverToBronze : bronzeToSilver;
            if (!bronze && !silver) {
                assertTrue(bronzeToSilver.targetId().apply(id).isEmpty(), id.toString());
                assertTrue(silverToBronze.targetId().apply(id).isEmpty(), id.toString());
                continue;
            }
            overlays++;
            Identifier target = forward.targetId().apply(id).orElseThrow();
            String expectedPath = id.getPath().startsWith("cover_")
                    ? "cover_" + (bronze ? "silver" : "bronze")
                    : id.getPath().replace(bronze ? "_bronze_" : "_silver_", bronze ? "_silver_" : "_bronze_");
            assertEquals(Identifier.fromNamespaceAndPath(id.getNamespace(), expectedPath), target);
            assertTrue(ids.contains(target), "Missing counterpart: " + target);
            assertEquals(id, reverse.targetId().apply(target).orElseThrow());
            assertTrue(reverse.targetId().apply(id).isEmpty(), "Wrong source metal: " + id);
        }
        assertTrue(overlays >= 2690, "Expected all ERYDON and Themelios inlays and both metal covers, found " + overlays);
    }

    @Test
    void metalCoversSwapBothWaysAndOnlyWhenTheirSourceMetalMatches() throws Exception {
        for (String source : Set.of("bronze", "silver")) {
            String target = source.equals("bronze") ? "silver" : "bronze";
            var plan = ErydonSwapCommand.resolveOverlayPlan(source, target);
            Identifier sourceId = Identifier.fromNamespaceAndPath("erydon", "cover_" + source);
            Identifier targetId = Identifier.fromNamespaceAndPath("erydon", "cover_" + target);
            assertEquals(targetId, plan.targetId().apply(sourceId).orElseThrow());
            assertTrue(plan.targetId().apply(targetId).isEmpty());
            for (Identifier excluded : Set.of(Identifier.fromNamespaceAndPath("erydon", "cover_black"),
                    Identifier.fromNamespaceAndPath("erydon", "cover_white"),
                    Identifier.fromNamespaceAndPath("themelios", "cover_" + source),
                    Identifier.fromNamespaceAndPath("daedalon", "cover_" + source),
                    Identifier.fromNamespaceAndPath("othermod", "cover_" + source),
                    Identifier.fromNamespaceAndPath("erydon", "cover_" + source + "_block"))) {
                assertTrue(plan.targetId().apply(excluded).isEmpty(), excluded.toString());
            }
        }
    }

    @Test
    void unrelatedNamespacesAndSolidBronzeRemainOutsideTheSelection() throws Exception {
        var plan = ErydonSwapCommand.resolveOverlayPlan("bronze", "silver");
        for (Identifier id : Set.of(Identifier.fromNamespaceAndPath("minecraft", "aganite_trim_bronze_block"),
                Identifier.fromNamespaceAndPath("othermod", "aganite_rosette_bronze_block"),
                Identifier.fromNamespaceAndPath("daedalon", "bronze_athena_statue"),
                Identifier.fromNamespaceAndPath("erydon", "aganite_herringbone_bronze_block"),
                Identifier.fromNamespaceAndPath("erydon", "chalstrom_calacattum_weave_bronze_block"))) {
            assertTrue(plan.targetId().apply(id).isEmpty(), id.toString());
        }
    }

    @Test
    void rejectsInvalidAndIdenticalMetals() {
        assertThrows(CommandSyntaxException.class, () -> ErydonSwapCommand.resolveOverlayPlan("gold", "silver"));
        assertThrows(CommandSyntaxException.class, () -> ErydonSwapCommand.resolveOverlayPlan("bronze", "gold"));
        assertThrows(CommandSyntaxException.class, () -> ErydonSwapCommand.resolveOverlayPlan("bronze", "Bronze"));
        assertThrows(CommandSyntaxException.class, () -> ErydonSwapCommand.resolveOverlayPlan("silver", "Silver"));
    }

    @Test
    void allScopesAndHelpParseAndKeepRadiusLimits() {
        var dispatcher = dispatcher();
        for (String command : Set.of("swap overlay", "swap overlay help",
                "swap chunk metal bronze silver", "swap chunk metal silver bronze",
                "swap radius metal bronze silver 1", "swap radius metal silver bronze 32",
                "swap box metal bronze silver ~ ~ ~ ~15 ~15 ~15",
                "swap overlay chunk bronze silver", "swap overlay chunk silver bronze",
                "swap overlay radius bronze silver 1", "swap overlay radius silver bronze 32",
                "swap overlay box bronze silver ~ ~ ~ ~15 ~15 ~15", "swap undolast")) {
            var parsed = dispatcher.parse(command, null);
            assertFalse(parsed.getReader().canRead(), command);
            assertTrue(parsed.getExceptions().isEmpty(), command);
            assertNotNull(parsed.getContext().getCommand(), command);
        }
        for (int radius : new int[]{0, 33}) {
            for (String prefix : Set.of("swap radius metal", "swap overlay radius")) {
                var parsed = dispatcher.parse(prefix + " bronze silver " + radius, null);
                assertFalse(parsed.getExceptions().isEmpty());
            }
        }
    }

    @Test
    void suggestionsOfferOnlyTheOppositeMetal() throws Exception {
        var dispatcher = dispatcher();
        for (String scope : Set.of("chunk", "radius", "box")) {
            assertEquals(Set.of("bronze", "silver"), suggestions(dispatcher, "swap " + scope + " metal "));
            assertEquals(Set.of("silver"), suggestions(dispatcher, "swap " + scope + " metal bronze "));
            assertEquals(Set.of("bronze"), suggestions(dispatcher, "swap " + scope + " metal Silver "));
        }
        assertEquals(Set.of("bronze", "silver"), suggestions(dispatcher, "swap overlay chunk "));
        assertEquals(Set.of("silver"), suggestions(dispatcher, "swap overlay chunk bronze "));
        assertEquals(Set.of("bronze"), suggestions(dispatcher, "swap overlay chunk Silver "));
        assertEquals(Set.of("silver"), suggestions(dispatcher, "swap overlay radius bronze s"));
    }

    private static CommandDispatcher<CommandSourceStack> dispatcher() {
        var dispatcher = new CommandDispatcher<CommandSourceStack>();
        dispatcher.register(ErydonSwapCommand.createCommand());
        return dispatcher;
    }

    private static Set<String> suggestions(CommandDispatcher<CommandSourceStack> dispatcher, String input) throws Exception {
        Set<String> values = new HashSet<>();
        for (var suggestion : SuggestionBox.fromFullTree(dispatcher).parse(input, operator).computeSuggestions().get().getList()) {
            values.add(suggestion.getText());
        }
        return values;
    }

    private static Set<Identifier> inventory() throws IOException {
        Set<Identifier> ids = new HashSet<>();
        try (var files = Files.list(Path.of("src/main/resources/assets/erydon/blockstates"))) {
            files.filter(path -> path.toString().endsWith(".json"))
                    .forEach(path -> ids.add(Identifier.fromNamespaceAndPath("erydon", path.getFileName().toString().replaceFirst("\\.json$", ""))));
        }
        for (String line : Files.readAllLines(Path.of("src/test/resources/swap/companion-blocks.tsv"))) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] fields = line.split("\t");
            for (String material : fields[2].split(",")) {
                ids.add(Identifier.fromNamespaceAndPath(fields[0], fields[1].replace("{material}", material)));
            }
        }
        return ids;
    }
}
