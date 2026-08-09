package com.rianpls.localclienttweaks;

public final class CommandInputNormalizer {
    private CommandInputNormalizer() {
    }

    public static String normalizeTarget(String raw) {
        return normalizeQuotedValue(raw);
    }

    public static boolean startsWithQuote(String raw) {
        if (raw == null) {
            return false;
        }
        String trimmed = raw.trim();
        return !trimmed.isEmpty() && trimmed.charAt(0) == '"';
    }

    /**
     * Splits {@code raw} into the first whitespace-delimited token and the rest.
     * Used by {@code /chatchange regex <pattern> <replacement>}: the pattern is
     * everything up to the first space (use {@code \s} inside the regex), the
     * remainder is the replacement.
     */
    public static String[] splitFirstToken(String raw) {
        if (raw == null) {
            return new String[] {"", ""};
        }

        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return new String[] {"", ""};
        }

        int split = 0;
        while (split < trimmed.length() && !Character.isWhitespace(trimmed.charAt(split))) {
            split++;
        }

        if (split >= trimmed.length()) {
            return new String[] {trimmed, ""};
        }

        return new String[] {trimmed.substring(0, split), trimmed.substring(split + 1)};
    }

    public static String normalizeQuotedValue(String raw) {
        if (raw == null) {
            return "";
        }

        String trimmed = raw.trim();
        if (trimmed.isEmpty()) {
            return "";
        }

        if (trimmed.charAt(0) != '"') {
            return trimmed;
        }

        int lastQuote = trimmed.lastIndexOf('"');
        if (lastQuote <= 0) {
            return trimmed.substring(1).trim();
        }

        return trimmed.substring(1, lastQuote);
    }
}
