package dev.hoyin1600p.vault_render_optimization.client.bugreport;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Removes personal details from bug-report text before it is previewed or sent: user-folder paths
 * (Windows, Linux and macOS), the player's name and UUID, and the OS account name.
 */
public final class BugReportScrubber {
    public static final String USER = "<user>";
    public static final String PLAYER = "<player>";
    public static final String UUID_MARK = "<uuid>";

    // C:\Users\Name\..., C:/Users/Name/..., and the doubled backslashes of escaped strings.
    // Supports spaces and internal apostrophes so names like "Jo Ann Smith" or "O'Connor" match whole.
    private static final Pattern WINDOWS_HOME = Pattern.compile(
            "(?i)\\b[a-z]:(?:\\\\{1,2}|/)users(?:\\\\{1,2}|/)(?:[^\\\\/\\r\\n\"'<>|:*?]|'(?=[^\\\\/\\r\\n\\s\"<>|:*?]))+");
    private static final Pattern UNIX_HOME = Pattern.compile(
            "(?<![\\w.])/(?:home|Users)/(?:[^/\\s\"']|'(?=[^/\\s\"']))+");
    private static final Pattern MINIMUM_NAME = Pattern.compile("[A-Za-z0-9_.\\-' ]{3,}");

    private record Replacement(Pattern pattern, String text) {
    }

    private final List<Pattern> homePaths = new ArrayList<>();
    private final List<Replacement> names = new ArrayList<>();
    private final List<Pattern> uuids = new ArrayList<>();

    /**
     * @param playerName the Minecraft username, or null
     * @param playerUuid the Minecraft UUID with or without dashes, or null
     * @param osUserName the operating-system account name, or null
     */
    public BugReportScrubber(String playerName, String playerUuid, String osUserName) {
        this(playerName, playerUuid, osUserName, System.getProperty("user.home"));
    }

    /**
     * @param playerName the Minecraft username, or null
     * @param playerUuid the Minecraft UUID with or without dashes, or null
     * @param osUserName the operating-system account name, or null
     * @param userHome the actual home directory path to redact before regex fallback, or null
     */
    public BugReportScrubber(String playerName, String playerUuid, String osUserName, String userHome) {
        addHomePath(userHome);
        addName(playerName, PLAYER);
        addName(osUserName, USER);
        if (playerUuid != null && !playerUuid.isBlank()) {
            String compact = playerUuid.replace("-", "").toLowerCase(Locale.ROOT);
            if (compact.length() == 32) {
                String dashed = compact.substring(0, 8) + "-" + compact.substring(8, 12) + "-"
                        + compact.substring(12, 16) + "-" + compact.substring(16, 20) + "-" + compact.substring(20);
                uuids.add(Pattern.compile("(?i)" + Pattern.quote(dashed)));
                uuids.add(Pattern.compile("(?i)" + Pattern.quote(compact)));
            }
        }
    }

    private void addHomePath(String rawHome) {
        if (rawHome == null) {
            return;
        }
        String normalized = rawHome.trim();
        while (normalized.length() > 1 && (normalized.endsWith("/") || normalized.endsWith("\\"))) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        // Skip root-only paths such as "/" or "C:" that would redact unrelated paths.
        if (normalized.length() < 4 || normalized.matches("(?i)[a-z]:")) {
            return;
        }
        Set<String> variants = new LinkedHashSet<>();
        variants.add(normalized);
        String forward = normalized.replace('\\', '/');
        String back = normalized.replace('/', '\\');
        variants.add(forward);
        variants.add(back);
        variants.add(back.replace("\\", "\\\\"));
        // Sort longest-first so escaped double-backslash forms match before single-backslash forms.
        List<String> ordered = new ArrayList<>(variants);
        ordered.sort(Comparator.comparingInt(String::length).reversed());
        for (String variant : ordered) {
            homePaths.add(Pattern.compile("(?i)" + Pattern.quote(variant) + "(?=$|[\\\\/\\s\"'<>|:*?,;)\\]])"));
        }
    }

    private void addName(String name, String replacement) {
        // Very short names would erase ordinary words; paths still catch the account folder.
        if (name != null && MINIMUM_NAME.matcher(name).matches()) {
            names.add(new Replacement(
                    Pattern.compile("(?i)(?<![A-Za-z0-9_])" + Pattern.quote(name) + "(?![A-Za-z0-9_])"),
                    Matcher.quoteReplacement(replacement)));
        }
    }

    public String scrub(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String result = text;
        String userReplacement = Matcher.quoteReplacement(USER);
        for (Pattern home : homePaths) {
            result = home.matcher(result).replaceAll(userReplacement);
        }
        result = WINDOWS_HOME.matcher(result).replaceAll(userReplacement);
        result = UNIX_HOME.matcher(result).replaceAll(userReplacement);
        for (Pattern uuid : uuids) {
            result = uuid.matcher(result).replaceAll(Matcher.quoteReplacement(UUID_MARK));
        }
        for (Replacement name : names) {
            result = name.pattern().matcher(result).replaceAll(name.text());
        }
        return result;
    }
}
