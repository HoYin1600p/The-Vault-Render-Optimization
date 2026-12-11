package dev.hoyin1600p.vault_render_optimization.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Optional;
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

        VaultVersion original = VaultVersion.parse("1.18.2-3.22.3.7286").orElseThrow();
        assertEquals(3, original.major());
        assertEquals(22, original.minor());
        assertEquals(3, original.patch());
        assertEquals("", original.flavor());
        assertEquals(7286, original.build());
        assertTrue(original.isOriginal());
        assertFalse(original.isRemastered());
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
}
