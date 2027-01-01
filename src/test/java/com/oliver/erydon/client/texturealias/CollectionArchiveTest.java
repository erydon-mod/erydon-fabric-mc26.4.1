package com.oliver.erydon.client.texturealias;

import static com.oliver.erydon.client.TestResourcePacks.info;
import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackSelectionConfig;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackCompatibility;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashSet;
import java.util.HexFormat;

/** Read real pack metadata before resolving textures. Test one optional tier per stack. */
final class CollectionArchiveTest {
    @Test void nativeAndCollectionProfiles() throws IOException, NoSuchAlgorithmException {
        SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        verify(Path.of("src/main/resources"), 16);
        for (int tier : new int[]{32, 64}) {
            String path = System.getenv("ERYDON_TILED_" + tier + "X_PACK");
            if (path != null && !path.isBlank()) verify(Path.of(path), tier);
        }
    }

    private void verify(Path path, int tier) throws IOException, NoSuchAlgorithmException {
        assertTrue(Files.exists(path), path::toString);
        String id = "file/" + path.getFileName();
        var profile = Pack.readMetaAndCreate(info(id), Files.isDirectory(path)
                        ? new PathPackResources.PathResourcesSupplier(path)
                        : new FilePackResources.FileResourcesSupplier(path),
                PackType.CLIENT_RESOURCES, new PackSelectionConfig(false, Pack.Position.TOP, false));
        assertNotNull(profile, id);
        assertEquals(PackCompatibility.COMPATIBLE, profile.getCompatibility(), id);
        try (var pack = TextureAliasResourcePack.wrapFamilyNamespaces(profile.open().findFirst().orElseThrow())) {
            if (tier == 16) return;
            var marker = CollectionResourcePackCompatibility.inspect(id, profile.getDescription().getString(), pack, 3);
            assertTrue(marker.compatible(), marker::toString);
            assertEquals(tier, marker.resolution().intValue());
            var sha = MessageDigest.getInstance("SHA-256");
            for (String namespace : TextureAliasResourcePack.FAMILY_NAMESPACES) {
                var manifest = TextureAliasManifest.load(pack, namespace);
                if (manifest == null) continue; // Physical fallback packs have no virtual aliases.
                assertEquals("unified-" + tier + "x", manifest.tier());
                var listed = new HashSet<Identifier>();
                pack.listResources(PackType.CLIENT_RESOURCES, namespace, "textures", (key, supplier) -> listed.add(key));
                for (String relative : manifest.aliases().keySet()) {
                    var key = Identifier.fromNamespaceAndPath(namespace, relative);
                    assertTrue(listed.contains(key), key::toString);
                    var supplier = pack.getResource(PackType.CLIENT_RESOURCES, key);
                    assertNotNull(supplier, key::toString);
                    try (var stream = supplier.get()) {
                        assertEquals(manifest.fileSha256(relative),
                                HexFormat.of().formatHex(sha.digest(stream.readAllBytes())), key::toString);
                    }
                }
            }
        }
    }
}
