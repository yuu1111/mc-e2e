package dev.mce2e.runner.report;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class ReportSanitizer {
    private static final Pattern WINDOWS_ABSOLUTE = Pattern.compile("(?i)(?<![A-Za-z0-9])[A-Z]:[\\\\/][^\\r\\n\"'<>|]*");

    private ReportSanitizer() {}

    public static String sanitize(String text, Path repoRoot) {
        if (text == null) {
            return null;
        }
        String sanitized = text;
        if (repoRoot != null) {
            Path normalized = repoRoot.toAbsolutePath().normalize();
            String backslash = normalized.toString();
            String slash = backslash.replace('\\', '/');
            sanitized = sanitized.replace(backslash + "\\", "");
            sanitized = sanitized.replace(backslash + "/", "");
            sanitized = sanitized.replace(slash + "/", "");
            sanitized = sanitized.replace(slash + "\\", "");
            sanitized = sanitized.replace(backslash, ".");
            sanitized = sanitized.replace(slash, ".");
        }
        sanitized = WINDOWS_ABSOLUTE.matcher(sanitized).replaceAll("[absolute-path]");
        return sanitized;
    }

    public static Object sanitizeObject(Object value, Path repoRoot) {
        if (value instanceof String text) {
            return sanitize(text, repoRoot);
        }
        if (value instanceof Map<?, ?> map) {
            Map<Object, Object> result = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                result.put(entry.getKey(), sanitizeObject(entry.getValue(), repoRoot));
            }
            return result;
        }
        if (value instanceof List<?> list) {
            List<Object> result = new ArrayList<>(list.size());
            for (Object item : list) {
                result.add(sanitizeObject(item, repoRoot));
            }
            return result;
        }
        return value;
    }
}
