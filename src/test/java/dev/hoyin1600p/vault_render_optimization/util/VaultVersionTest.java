package dev.hoyin1600p.vault_render_optimization.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;
import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.fml.loading.moddiscovery.ModFileInfo;
import net.minecraftforge.forgespi.language.IModInfo;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.junit.jupiter.api.Test;

class VaultVersionTest {
    @Test
    void parsesRemasteredAndOriginalFormats() {
        VaultVersion remastered = VaultVersion.parse("1.18.2-22.0.3-remastered.7285").orElseThrow();
        assertEquals(22, remastered.major());
        assertEquals(0, remastered.minor());
        assertEquals(3, remastered.patch());
        assertEquals("remastered", remastered.flavor());
        assertEquals(7285, remastered.build());
        assertTrue(remastered.isRemastered());
        assertFalse(remastered.isOriginal());
        assertTrue(remastered.isKnownTrack());

        VaultVersion original = VaultVersion.parse("1.18.2-3.22.3.7286").orElseThrow();
        assertEquals(3, original.major());
        assertEquals(22, original.minor());
        assertEquals(3, original.patch());
        assertEquals("", original.flavor());
        assertEquals(7286, original.build());
        assertTrue(original.isOriginal());
        assertFalse(original.isRemastered());
        assertTrue(original.isKnownTrack());
    }

    @Test
    void rejectsNullBlankAndMalformedStrings() {
        assertEquals(Optional.empty(), VaultVersion.parse(null));
        assertEquals(Optional.empty(), VaultVersion.parse(""));
        assertEquals(Optional.empty(), VaultVersion.parse("   "));
        assertEquals(Optional.empty(), VaultVersion.parse("0.0NONE"));
        assertEquals(Optional.empty(), VaultVersion.parse("1.18.2-22.0"));
        assertEquals(Optional.empty(), VaultVersion.parse("1.18.2-999999999999.0.0"));
    }

    @Test
    void readsVersionAndBblibDependencyFromLoadingModList() {
        assertEquals(Optional.empty(), VaultVersion.fromLoadingModList(null));
        assertFalse(VaultVersion.declaresBblibDependency(null));

        LoadingModList emptyList = mock(LoadingModList.class);
        when(emptyList.getModFileById(ModIds.THE_VAULT)).thenReturn(null);
        assertEquals(Optional.empty(), VaultVersion.fromLoadingModList(emptyList));
        assertFalse(VaultVersion.declaresBblibDependency(emptyList));

        IModInfo.ModVersion forgeDep = mock(IModInfo.ModVersion.class);
        when(forgeDep.getModId()).thenReturn("forge");
        IModInfo.ModVersion bblibDep = mock(IModInfo.ModVersion.class);
        when(bblibDep.getModId()).thenReturn("bblib");

        IModInfo vaultInfo = mock(IModInfo.class);
        when(vaultInfo.getModId()).thenReturn(ModIds.THE_VAULT);
        when(vaultInfo.getVersion()).thenReturn(new DefaultArtifactVersion("1.18.2-3.21.77"));
        doReturn(List.of(forgeDep, bblibDep)).when(vaultInfo).getDependencies();

        ModFileInfo modFile = mock(ModFileInfo.class);
        when(modFile.getMods()).thenReturn(List.of(vaultInfo));

        LoadingModList modList = mock(LoadingModList.class);
        when(modList.getModFileById(ModIds.THE_VAULT)).thenReturn(modFile);

        VaultVersion parsed = VaultVersion.fromLoadingModList(modList).orElseThrow();
        assertEquals("1.18.2-3.21.77", parsed.raw());
        assertTrue(VaultVersion.declaresBblibDependency(modList));

        // Missing bblib or null version fail safely.
        IModInfo noBblibInfo = mock(IModInfo.class);
        when(noBblibInfo.getModId()).thenReturn(ModIds.THE_VAULT);
        when(noBblibInfo.getVersion()).thenReturn(null);
        doReturn(List.of(forgeDep)).when(noBblibInfo).getDependencies();
        when(modFile.getMods()).thenReturn(List.of(noBblibInfo));
        assertEquals(Optional.empty(), VaultVersion.fromLoadingModList(modList));
        assertFalse(VaultVersion.declaresBblibDependency(modList));
    }
}
