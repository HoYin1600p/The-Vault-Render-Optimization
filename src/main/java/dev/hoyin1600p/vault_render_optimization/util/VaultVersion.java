package dev.hoyin1600p.vault_render_optimization.util;

import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraftforge.fml.loading.LoadingModList;
import net.minecraftforge.forgespi.language.IModInfo;

/**
 * Parses Vault Hunters ({@code the_vault}) Forge mod versions from Forge's mod metadata without
 * inspecting Vault {@code .class} files.
 *
 * <p>Supported official formats:
 * <ul>
 *   <li>Remastered: {@code 1.18.2-22.0.x-remastered.<build>} (and older {@code 1.18.2-20.0.x-remastered[.<build>]})</li>
 *   <li>Original VH3: {@code 1.18.2-3.22.x.<build>} (and older {@code 1.18.2-3.21.x[.<build>]})</li>
 * </ul>
 *
 * <p>{@code IMixinConfigPlugin.onLoad} runs before Forge builds {@code ModList}, so bootstrap
 * checks read the same Forge mod metadata from {@link LoadingModList}.
 */
public record VaultVersion(int major, int minor, int patch, String flavor, int build, String raw) {
    private static final String BBLIB_MOD_ID = "bblib";
    private static final String MC_PREFIX = "1.18.2-";
    private static final Pattern VERSION_PATTERN = Pattern.compile(
            "^(\\d+)\\.(\\d+)\\.(\\d+)(?:-([a-zA-Z][a-zA-Z0-9_-]*))?(?:\\.(\\d+))?$"
    );

    public VaultVersion {
        flavor = flavor == null ? "" : flavor.toLowerCase(Locale.ROOT);
        raw = raw == null ? "" : raw;
    }

    /**
     * Parses a raw {@code the_vault} Forge version string. Returns empty for {@code null}, blank,
     * or unrecognized formats.
     */
    public static Optional<VaultVersion> parse(String raw) {
        if (raw == null) {
            return Optional.empty();
        }
        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return Optional.empty();
        }
        String body = trimmed.startsWith(MC_PREFIX) ? trimmed.substring(MC_PREFIX.length()) : trimmed;
        Matcher matcher = VERSION_PATTERN.matcher(body);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            int major = Integer.parseInt(matcher.group(1));
            int minor = Integer.parseInt(matcher.group(2));
            int patch = Integer.parseInt(matcher.group(3));
            String flavor = matcher.group(4) == null ? "" : matcher.group(4);
            int build = matcher.group(5) == null ? -1 : Integer.parseInt(matcher.group(5));
            return Optional.of(new VaultVersion(major, minor, patch, flavor, build, trimmed));
        } catch (NumberFormatException overflow) {
            return Optional.empty();
        }
    }

    /**
     * Reads {@code the_vault}'s raw Forge version string from {@link LoadingModList} without
     * opening any class files.
     */
    public static Optional<String> rawFromLoadingModList(LoadingModList modList) {
        if (modList == null) {
            return Optional.empty();
        }
        try {
            var modFile = modList.getModFileById(ModIds.THE_VAULT);
            if (modFile == null) {
                return Optional.empty();
            }
            for (IModInfo info : modFile.getMods()) {
                if (ModIds.THE_VAULT.equals(info.getModId())) {
                    return Optional.ofNullable(info.getVersion()).map(Object::toString);
                }
            }
            return Optional.empty();
        } catch (RuntimeException | LinkageError unavailable) {
            return Optional.empty();
        }
    }

    /**
     * Reads and parses {@code the_vault}'s version from Forge's early {@link LoadingModList}
     * during mixin bootstrap (before {@code ModList} is constructed), without opening class files.
     */
    public static Optional<VaultVersion> fromLoadingModList(LoadingModList modList) {
        return rawFromLoadingModList(modList).flatMap(VaultVersion::parse);
    }

    /**
     * Whether {@code the_vault}'s Forge metadata declares a {@code bblib} dependency (used to
     * identify bblib-backed 3.21.77+ custom builds without reading class files).
     */
    public static boolean declaresBblibDependency(LoadingModList modList) {
        if (modList == null) {
            return false;
        }
        try {
            var modFile = modList.getModFileById(ModIds.THE_VAULT);
            if (modFile == null) {
                return false;
            }
            for (IModInfo info : modFile.getMods()) {
                if (ModIds.THE_VAULT.equals(info.getModId())) {
                    for (IModInfo.ModVersion dep : info.getDependencies()) {
                        if (BBLIB_MOD_ID.equals(dep.getModId())) {
                            return true;
                        }
                    }
                }
            }
            return false;
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }

    public boolean isRemastered() {
        return "remastered".equals(flavor);
    }

    public boolean isOriginal() {
        return flavor.isEmpty();
    }

    public boolean isKnownTrack() {
        return isRemastered() || isOriginal();
    }

    public boolean atLeast(int minMajor, int minMinor, int minPatch) {
        return atLeast(minMajor, minMinor, minPatch, -1);
    }

    /**
     * Compares {@code (major, minor, patch)} first; when equal and {@code minBuild > 0}, requires a
     * present build number {@code >= minBuild}.
     */
    public boolean atLeast(int minMajor, int minMinor, int minPatch, int minBuild) {
        int cmp = compareRelease(minMajor, minMinor, minPatch);
        if (cmp != 0) {
            return cmp > 0;
        }
        return minBuild <= 0 || build >= minBuild;
    }

    /**
     * Compares {@code (major, minor, patch)} first; when equal, requires a present build number
     * {@code <= maxBuild} so un-numbered or later builds on that patch conservatively return
     * {@code false}.
     */
    public boolean atMost(int maxMajor, int maxMinor, int maxPatch, int maxBuild) {
        int cmp = compareRelease(maxMajor, maxMinor, maxPatch);
        if (cmp != 0) {
            return cmp < 0;
        }
        return build > 0 && build <= maxBuild;
    }

    private int compareRelease(int otherMajor, int otherMinor, int otherPatch) {
        if (major != otherMajor) {
            return Integer.compare(major, otherMajor);
        }
        if (minor != otherMinor) {
            return Integer.compare(minor, otherMinor);
        }
        return Integer.compare(patch, otherPatch);
    }

    /** Vault 22.0.0-remastered+ and 3.22.0+ cache event listeners in firing order. */
    public boolean hasCachedEventListeners() {
        return (isRemastered() && atLeast(22, 0, 0))
                || (isOriginal() && atLeast(3, 22, 0));
    }

    /**
     * Vault 22.0.0-remastered.7209+, 3.22.0.7209+ (3.22.0.7210+), and bblib-backed custom 3.21.77+
     * builds cache the learned-ability list and invalidate it on update.
     */
    public boolean hasCachedLearnedAbilities(boolean hasBblibDependency) {
        if (isRemastered()) {
            return atLeast(22, 0, 0, 7209);
        }
        if (isOriginal()) {
            return atLeast(3, 22, 0, 7209)
                    || (hasBblibDependency && major == 3 && minor == 21 && patch >= 77);
        }
        return false;
    }

    /** Vault 22.0.0-remastered.7209+ and 3.22.0.7209+ cache tool models and armor render state. */
    public boolean hasRenderCaches7209() {
        return (isRemastered() && atLeast(22, 0, 0, 7209))
                || (isOriginal() && atLeast(3, 22, 0, 7209));
    }

    /**
     * Vault shipped its own {@code MixinSpawnerBlockRenderer} culling in 22.0.0-remastered.7209
     * through 22.0.1-remastered.7249 and 3.22.0.7209 through 3.22.1.7227, then removed the
     * iSpawner mixin by 22.0.1-remastered.7263 / 3.22.2 when replacing iSpawner with native Vault
     * spawners.
     */
    public boolean hasISpawnerRendererCull() {
        return (isRemastered() && atLeast(22, 0, 0, 7209) && atMost(22, 0, 1, 7249))
                || (isOriginal() && atLeast(3, 22, 0, 7209) && atMost(3, 22, 1, 7227));
    }

    /**
     * Vault 22.0.1-remastered.7237+ and 3.22.1.7237+ (shipped publicly in 3.22.2+) cancel
     * {@code ItemStack.setEntityRepresentation} on empty stacks directly in Vault's own mixin.
     */
    public boolean hasEmptyItemStackEntityFix() {
        return (isRemastered() && atLeast(22, 0, 1, 7237))
                || (isOriginal() && atLeast(3, 22, 1, 7237));
    }
}
