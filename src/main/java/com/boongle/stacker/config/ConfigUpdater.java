package com.boongle.stacker.config;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.Plugin;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Updates YAML configuration files by inserting new keys from the bundled default
 * resource into their exact hierarchical position while preserving existing values and comments.
 */
public final class ConfigUpdater {

    private static final Pattern KEY_LINE_PATTERN = Pattern.compile("^(\\s*)([^#\\s][^:]*?):(.*)$");

    private ConfigUpdater() {
    }

    public static boolean update(Plugin plugin, String resourceName, File targetFile) throws IOException {
        try (InputStream stream = plugin.getResource(resourceName)) {
            if (stream == null) {
                throw new IOException("Missing bundled resource: " + resourceName);
            }
            return update(stream, targetFile);
        }
    }

    public static boolean update(InputStream defaultStream, File targetFile) throws IOException {
        List<String> defaultLines = readAllLines(defaultStream);
        if (!targetFile.exists()) {
            if (targetFile.getParentFile() != null) {
                targetFile.getParentFile().mkdirs();
            }
            Files.write(targetFile.toPath(), defaultLines, StandardCharsets.UTF_8);
            return true;
        }

        List<DefaultEntry> defaultEntries = parseDefaultEntries(defaultLines);
        YamlConfiguration existingConfig = YamlConfiguration.loadConfiguration(targetFile);
        List<String> targetLines = new ArrayList<>(Files.readAllLines(targetFile.toPath(), StandardCharsets.UTF_8));

        boolean modified = false;
        for (DefaultEntry entry : defaultEntries) {
            if (existingConfig.contains(entry.path, true)) {
                continue;
            }
            insertEntry(targetLines, entry);
            existingConfig.set(entry.path, entry.isSection ? existingConfig.createSection(entry.path) : "added");
            modified = true;
        }

        if (modified) {
            Files.write(targetFile.toPath(), targetLines, StandardCharsets.UTF_8);
        }
        return modified;
    }

    private static List<String> readAllLines(InputStream stream) throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }
        return lines;
    }

    private static List<DefaultEntry> parseDefaultEntries(List<String> lines) {
        List<DefaultEntry> entries = new ArrayList<>();
        Deque<PathFrame> stack = new ArrayDeque<>();
        Map<String, String> lastChildByParent = new HashMap<>();

        List<String> pendingComments = new ArrayList<>();
        int i = 0;
        while (i < lines.size()) {
            String line = lines.get(i);
            String trimmed = line.trim();

            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                pendingComments.add(line);
                i++;
                continue;
            }

            if (trimmed.startsWith("- ") || trimmed.equals("-")) {
                i++;
                continue;
            }

            Matcher matcher = KEY_LINE_PATTERN.matcher(line);
            if (!matcher.matches()) {
                pendingComments.clear();
                i++;
                continue;
            }

            int indent = matcher.group(1).length();
            String rawKey = stripQuotes(matcher.group(2).trim());
            String afterColon = matcher.group(3).trim();

            while (!stack.isEmpty() && stack.peek().indent >= indent) {
                stack.pop();
            }

            String parentPath = stack.isEmpty() ? null : stack.peek().path;
            String fullPath = parentPath == null ? rawKey : parentPath + "." + rawKey;
            String previousSibling = lastChildByParent.get(parentPath == null ? "" : parentPath);

            boolean isSection = afterColon.isEmpty() && hasIndentedChildKey(lines, i + 1, indent);

            List<String> entryLines = new ArrayList<>();
            entryLines.add(line);

            int nextIndex = i + 1;
            if (!isSection) {
                while (nextIndex < lines.size()) {
                    String nextLine = lines.get(nextIndex);
                    String nextTrimmed = nextLine.trim();
                    if (nextTrimmed.isEmpty() || nextTrimmed.startsWith("#")) {
                        break;
                    }
                    int nextIndent = countLeadingSpaces(nextLine);
                    if (nextIndent > indent || (nextIndent == indent && (nextTrimmed.startsWith("- ") || nextTrimmed.equals("-")))) {
                        entryLines.add(nextLine);
                        nextIndex++;
                    } else {
                        break;
                    }
                }
            }

            entries.add(new DefaultEntry(
                    fullPath,
                    parentPath,
                    previousSibling,
                    indent,
                    isSection,
                    new ArrayList<>(pendingComments),
                    entryLines
            ));
            pendingComments.clear();

            lastChildByParent.put(parentPath == null ? "" : parentPath, fullPath);
            if (isSection) {
                stack.push(new PathFrame(fullPath, indent));
            }

            i = nextIndex;
        }

        return entries;
    }

    private static boolean hasIndentedChildKey(List<String> lines, int startIdx, int parentIndent) {
        for (int i = startIdx; i < lines.size(); i++) {
            String line = lines.get(i);
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int indent = countLeadingSpaces(line);
            if (indent <= parentIndent) {
                return false;
            }
            if (trimmed.startsWith("- ") || trimmed.equals("-")) {
                return false;
            }
            return KEY_LINE_PATTERN.matcher(line).matches();
        }
        return false;
    }

    private static void insertEntry(List<String> targetLines, DefaultEntry entry) {
        int insertIndex = -1;

        if (entry.previousSiblingPath != null) {
            int siblingLine = findPathLineIndex(targetLines, entry.previousSiblingPath);
            if (siblingLine != -1) {
                insertIndex = findEndOfBlock(targetLines, siblingLine);
            }
        }

        if (insertIndex == -1 && entry.parentPath != null) {
            int parentLine = findPathLineIndex(targetLines, entry.parentPath);
            if (parentLine != -1) {
                String pLine = targetLines.get(parentLine);
                if (pLine.trim().endsWith(": {}") || pLine.trim().endsWith(":{}")) {
                    int colonIdx = pLine.indexOf(':');
                    targetLines.set(parentLine, pLine.substring(0, colonIdx + 1));
                }
                insertIndex = parentLine + 1;
            }
        }

        if (insertIndex == -1) {
            insertIndex = targetLines.size();
        }

        List<String> toInsert = new ArrayList<>();
        boolean skipLeadingBlanks = (insertIndex == 0)
                || (entry.previousSiblingPath == null && entry.parentPath != null);
        for (String commentLine : entry.leadingComments) {
            if (skipLeadingBlanks && commentLine.trim().isEmpty()) {
                continue;
            }
            skipLeadingBlanks = false;
            toInsert.add(commentLine);
        }
        toInsert.addAll(entry.valueLines);

        targetLines.addAll(insertIndex, toInsert);
    }

    private static int findPathLineIndex(List<String> lines, String targetPath) {
        Deque<PathFrame> stack = new ArrayDeque<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("- ") || trimmed.equals("-")) {
                continue;
            }
            Matcher matcher = KEY_LINE_PATTERN.matcher(line);
            if (!matcher.matches()) {
                continue;
            }
            int indent = matcher.group(1).length();
            String key = stripQuotes(matcher.group(2).trim());

            while (!stack.isEmpty() && stack.peek().indent >= indent) {
                stack.pop();
            }

            String parentPath = stack.isEmpty() ? null : stack.peek().path;
            String currentPath = parentPath == null ? key : parentPath + "." + key;

            if (currentPath.equals(targetPath)) {
                return i;
            }
            stack.push(new PathFrame(currentPath, indent));
        }
        return -1;
    }

    private static int findEndOfBlock(List<String> lines, int keyLineIndex) {
        int keyIndent = countLeadingSpaces(lines.get(keyLineIndex));
        int lastContentLine = keyLineIndex;

        for (int i = keyLineIndex + 1; i < lines.size(); i++) {
            String line = lines.get(i);
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int indent = countLeadingSpaces(line);
            if (indent > keyIndent || (indent == keyIndent && (trimmed.startsWith("- ") || trimmed.equals("-")))) {
                lastContentLine = i;
            } else {
                break;
            }
        }
        return lastContentLine + 1;
    }

    private static int countLeadingSpaces(String line) {
        int count = 0;
        while (count < line.length() && line.charAt(count) == ' ') {
            count++;
        }
        return count;
    }

    private static String stripQuotes(String s) {
        if (s.length() >= 2 && ((s.startsWith("\"") && s.endsWith("\"")) || (s.startsWith("'") && s.endsWith("'")))) {
            return s.substring(1, s.length() - 1);
        }
        return s;
    }

    private static final class PathFrame {
        final String path;
        final int indent;

        PathFrame(String path, int indent) {
            this.path = path;
            this.indent = indent;
        }
    }

    private static final class DefaultEntry {
        final String path;
        final String parentPath;
        final String previousSiblingPath;
        final int indent;
        final boolean isSection;
        final List<String> leadingComments;
        final List<String> valueLines;

        DefaultEntry(String path, String parentPath, String previousSiblingPath, int indent,
                     boolean isSection, List<String> leadingComments, List<String> valueLines) {
            this.path = path;
            this.parentPath = parentPath;
            this.previousSiblingPath = previousSiblingPath;
            this.indent = indent;
            this.isSection = isSection;
            this.leadingComments = leadingComments;
            this.valueLines = valueLines;
        }
    }
}
