package dev.hoyin1600p.vault_render_optimization.client.bugreport;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Finds the newest Minecraft crash report and pulls out its exception line. */
public final class CrashReports {
    public static final int MAX_REPORT_BYTES = 512 * 1024;
    private static final Pattern THROWABLE_LINE = Pattern.compile(
            "^(?:Caused by: )?[\\w$]+(?:\\.[\\w$]+)+(?:Exception|Error|Throwable)\\b.*");

    private CrashReports() {
    }

    /** The most recently modified {@code .txt} in the folder, if any. */
    public static Optional<Path> newest(Path crashReportsDirectory) {
        if (!Files.isDirectory(crashReportsDirectory)) {
            return Optional.empty();
        }
        try (Stream<Path> files = Files.list(crashReportsDirectory)) {
            return files.filter(Files::isRegularFile)
                    .filter(file -> file.getFileName().toString().endsWith(".txt"))
                    .max(Comparator.comparingLong(CrashReports::modified));
        } catch (IOException failure) {
            return Optional.empty();
        }
    }

    /** Reads up to {@link #MAX_REPORT_BYTES} leniently so oversized crash reports cannot freeze the client. */
    public static String read(Path file) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        boolean truncated = false;
        try (InputStream input = Files.newInputStream(file)) {
            int remaining = MAX_REPORT_BYTES;
            while (remaining > 0) {
                int read = input.read(buffer, 0, Math.min(buffer.length, remaining));
                if (read < 0) {
                    break;
                }
                output.write(buffer, 0, read);
                remaining -= read;
            }
            if (remaining == 0 && input.read() >= 0) {
                truncated = true;
            }
        }
        String text = output.toString(StandardCharsets.UTF_8);
        if (truncated) {
            text += "\n\n[Truncated by VRO: crash report exceeded " + (MAX_REPORT_BYTES / 1024) + " KiB preview limit.]\n";
        }
        return text;
    }

    /**
     * The exception line of a vanilla crash report: the first non-blank line after "Description:".
     * Falls back to the first line that looks like a throwable, or an empty string.
     */
    public static String exceptionLine(String report) {
        String[] lines = report.split("\\R");
        for (int i = 0; i < lines.length; i++) {
            if (lines[i].startsWith("Description:")) {
                for (int j = i + 1; j < lines.length; j++) {
                    String line = lines[j].strip();
                    if (!line.isEmpty()) {
                        return line;
                    }
                }
            }
        }
        for (String line : lines) {
            String stripped = line.strip();
            if (THROWABLE_LINE.matcher(stripped).matches()) {
                return stripped;
            }
        }
        return "";
    }

    private static long modified(Path file) {
        try {
            return Files.getLastModifiedTime(file).toMillis();
        } catch (IOException failure) {
            return Long.MIN_VALUE;
        }
    }
}
