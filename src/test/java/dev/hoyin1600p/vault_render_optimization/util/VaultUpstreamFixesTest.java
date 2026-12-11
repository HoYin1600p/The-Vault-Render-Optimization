package dev.hoyin1600p.vault_render_optimization.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.jar.Manifest;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;

class VaultUpstreamFixesTest {
    private static final Set<String> ALL_SEVEN = Set.of(
            "VaultEventMixin",
            "ClientAbilityDataMixin",
            "ToolItemRendererMixin",
            "VaultArmorItemMixin",
            "VaultArmorRenderPropertiesMixin",
            "ISpawnerRendererMixin",
            "EmptyItemStackEntityReferenceMixin"
    );

    @Test
    void coversEveryFixVaultShipsItself() {
        assertEquals(ALL_SEVEN, VaultUpstreamFixes.TRACKED_MIXINS);
    }

    @Test
    void remasteredTrackAbsorbsExactlyWhatEachReleaseShips() {
        assertEquals(Set.of(), VaultUpstreamFixes.absorbedFixes("1.18.2-20.0.3-remastered"));
        assertEquals(Set.of(), VaultUpstreamFixes.absorbedFixes("1.18.2-20.0.3-remastered.6909"));

        assertEquals(Set.of("VaultEventMixin"),
                VaultUpstreamFixes.absorbedFixes("1.18.2-22.0.0-remastered.7152"));

        Set<String> through7209 = Set.of(
                "VaultEventMixin",
                "ClientAbilityDataMixin",
                "ToolItemRendererMixin",
                "VaultArmorItemMixin",
                "VaultArmorRenderPropertiesMixin",
                "ISpawnerRendererMixin"
        );
        assertEquals(through7209, VaultUpstreamFixes.absorbedFixes("1.18.2-22.0.0-remastered.7209"));
        assertEquals(through7209, VaultUpstreamFixes.absorbedFixes("1.18.2-22.0.1-remastered.7226"));

        assertEquals(ALL_SEVEN, VaultUpstreamFixes.absorbedFixes("1.18.2-22.0.1-remastered.7237"));
        assertEquals(ALL_SEVEN, VaultUpstreamFixes.absorbedFixes("1.18.2-22.0.1-remastered.7249"));

        // 22.0.2+ dropped MixinSpawnerBlockRenderer along with iSpawner.
        Set<String> from2202 = Set.of(
                "VaultEventMixin",
                "ClientAbilityDataMixin",
                "ToolItemRendererMixin",
                "VaultArmorItemMixin",
                "VaultArmorRenderPropertiesMixin",
                "EmptyItemStackEntityReferenceMixin"
        );
        assertEquals(from2202, VaultUpstreamFixes.absorbedFixes("1.18.2-22.0.2-remastered.7275"));
        assertEquals(from2202, VaultUpstreamFixes.absorbedFixes("1.18.2-22.0.3-remastered.7285"));
        assertEquals(from2202, VaultUpstreamFixes.absorbedFixes("1.18.2-22.0.4-remastered"));
        assertEquals(from2202, VaultUpstreamFixes.absorbedFixes("1.18.2-22.1.0-remastered.8000"));
    }

    @Test
    void originalTrackAndWoldsAbsorbExactlyWhatEachReleaseShips() {
        assertEquals(Set.of(), VaultUpstreamFixes.absorbedFixes("1.18.2-3.21.5.6573"));
        assertEquals(Set.of(), VaultUpstreamFixes.absorbedFixes("1.18.2-3.21.6.6884"));
        assertEquals(Set.of(), VaultUpstreamFixes.absorbedFixes("1.18.2-3.21.62"));
        assertEquals(Set.of("ClientAbilityDataMixin"), VaultUpstreamFixes.absorbedFixes("1.18.2-3.21.77"));

        Set<String> through3221 = Set.of(
                "VaultEventMixin",
                "ClientAbilityDataMixin",
                "ToolItemRendererMixin",
                "VaultArmorItemMixin",
                "VaultArmorRenderPropertiesMixin",
                "ISpawnerRendererMixin"
        );
        assertEquals(through3221, VaultUpstreamFixes.absorbedFixes("1.18.2-3.22.0.7210"));
        assertEquals(through3221, VaultUpstreamFixes.absorbedFixes("1.18.2-3.22.1.7227"));

        // 3.22.2+ dropped MixinSpawnerBlockRenderer along with iSpawner and added EmptyItemStack fix.
        Set<String> from3222 = Set.of(
                "VaultEventMixin",
                "ClientAbilityDataMixin",
                "ToolItemRendererMixin",
                "VaultArmorItemMixin",
                "VaultArmorRenderPropertiesMixin",
                "EmptyItemStackEntityReferenceMixin"
        );
        assertEquals(from3222, VaultUpstreamFixes.absorbedFixes("1.18.2-3.22.2.7276"));
        assertEquals(from3222, VaultUpstreamFixes.absorbedFixes("1.18.2-3.22.3.7286"));
        assertEquals(from3222, VaultUpstreamFixes.absorbedFixes("1.18.2-3.22.4"));
        assertEquals(from3222, VaultUpstreamFixes.absorbedFixes("1.18.2-3.23.0.8000"));
    }

    @Test
    void unknownOrMalformedVersionsNeverClaimAbsorbed() {
        assertEquals(Set.of(), VaultUpstreamFixes.absorbedFixes((String) null));
        assertEquals(Set.of(), VaultUpstreamFixes.absorbedFixes(""));
        assertEquals(Set.of(), VaultUpstreamFixes.absorbedFixes("0.0NONE"));
        assertEquals(Set.of(), VaultUpstreamFixes.absorbedFixes("${file.jarVersion}"));
        assertEquals(Set.of(), VaultUpstreamFixes.absorbedFixes("1.18.2-22.0.3-custom.9000"));
        assertFalse(VaultUpstreamFixes.absorbed("NotAVaultFix", "1.18.2-22.0.3-remastered.7285"));
        assertFalse(VaultUpstreamFixes.absorbed(null, "1.18.2-22.0.3-remastered.7285"));
        assertTrue(VaultUpstreamFixes.absorbed("VaultEventMixin", "1.18.2-22.0.3-remastered.7285"));
    }

    @Test
    void versionDecisionsMatchLocalVaultFixturesWhenPresent() throws Exception {
        Path libsDir = Path.of("libs");
        if (!Files.isDirectory(libsDir)) {
            return;
        }
        List<Path> jars;
        try (var files = Files.list(libsDir)) {
            jars = files.filter(path -> path.getFileName().toString().startsWith("the_vault-")
                    && path.toString().endsWith(".jar")).sorted().toList();
        }
        if (jars.isEmpty()) {
            return;
        }
        Map<String, String[]> expectedByteMarkers = Map.of(
                "VaultEventMixin", new String[]{"iskallia/vault/core/event/Event.class", "orderedListeners"},
                "ClientAbilityDataMixin", new String[]{"iskallia/vault/client/data/ClientAbilityData.class", "learnedAbilitiesOutdated"},
                "ToolItemRendererMixin", new String[]{"iskallia/vault/item/render/ToolItemRenderer.class", "HEAD_MODELS"},
                "VaultArmorItemMixin", new String[]{"iskallia/vault/item/gear/VaultArmorItem.class", "cachedArmourTexture"},
                "VaultArmorRenderPropertiesMixin", new String[]{"iskallia/vault/gear/renderer/VaultArmorRenderProperties.class", "layerFactoryFor"},
                "ISpawnerRendererMixin", new String[]{"iskallia/vault/mixin/MixinSpawnerBlockRenderer.class", "cullLikeEveryOtherBlockEntity"},
                "EmptyItemStackEntityReferenceMixin", new String[]{"iskallia/vault/mixin/MixinItemStack.class", "keepEmptyStacksFreeOfEntityLinks"}
        );
        for (Path jar : jars) {
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                String version = readJarVersion(zip);
                assertNotNull(version, "Missing Implementation-Version in " + jar);
                for (Map.Entry<String, String[]> entry : expectedByteMarkers.entrySet()) {
                    String mixin = entry.getKey();
                    ZipEntry cls = zip.getEntry(entry.getValue()[0]);
                    boolean inJar = false;
                    if (cls != null) {
                        try (InputStream stream = zip.getInputStream(cls)) {
                            inJar = new String(stream.readAllBytes(), StandardCharsets.ISO_8859_1)
                                    .contains(entry.getValue()[1]);
                        }
                    }
                    assertEquals(inJar, VaultUpstreamFixes.absorbed(mixin, version),
                            jar.getFileName() + " (" + version + ") for " + mixin);
                }
            }
        }
    }

    private static String readJarVersion(ZipFile zip) throws Exception {
        ZipEntry mfEntry = zip.getEntry("META-INF/MANIFEST.MF");
        if (mfEntry == null) {
            return null;
        }
        try (InputStream stream = zip.getInputStream(mfEntry)) {
            Manifest manifest = new Manifest(stream);
            return manifest.getMainAttributes().getValue("Implementation-Version");
        }
    }
}
