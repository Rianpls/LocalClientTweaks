package com.rianpls.localclienttweaks;

import org.jetbrains.annotations.Nullable;

public final class LocalChatCommandParser {
    private LocalChatCommandParser() {
    }

    /**
     * Extracts the raw message from a {@code /lct chat <message>} input,
     * preserving inner whitespace exactly as typed. Returns null for any
     * other input, an empty string for {@code /lct chat} with no message.
     */
    @Nullable
    public static String extractRawMessage(String input) {
        if (input == null) {
            return null;
        }

        int i = skipWhitespace(input, 0);
        if (i >= input.length() || input.charAt(i) != '/') {
            return null;
        }

        int rootEnd = tokenEnd(input, i + 1);
        if (!LocalCommandNames.ROOT.equals(input.substring(i + 1, rootEnd))) {
            return null;
        }

        int subStart = skipWhitespace(input, rootEnd);
        int subEnd = tokenEnd(input, subStart);
        if (!LocalCommandNames.SUB_CHAT.equals(input.substring(subStart, subEnd))) {
            return null;
        }

        int messageStart = subEnd;
        if (messageStart < input.length() && Character.isWhitespace(input.charAt(messageStart))) {
            // Drop only the delimiter between the subcommand and the argument.
            messageStart++;
        }

        return input.substring(messageStart);
    }

    private static int skipWhitespace(String input, int from) {
        int i = from;
        while (i < input.length() && Character.isWhitespace(input.charAt(i))) {
            i++;
        }
        return i;
    }

    private static int tokenEnd(String input, int from) {
        int i = from;
        while (i < input.length() && !Character.isWhitespace(input.charAt(i))) {
            i++;
        }
        return i;
    }
}
