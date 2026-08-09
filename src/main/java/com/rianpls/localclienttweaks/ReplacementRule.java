package com.rianpls.localclienttweaks;

import net.minecraft.text.Text;

import java.util.regex.Pattern;

public sealed interface ReplacementRule {
    /**
     * Plain-text needle. With {@code wholeWord}, a match is rejected when the
     * adjacent characters are letters, digits or underscores.
     */
    record Literal(String needle, Text replacement, boolean wholeWord) implements ReplacementRule {
    }

    /**
     * Regex rule. The replacement template is a legacy-formatted string where
     * {@code $0}..{@code $9} expand to match groups and {@code $$} to a literal dollar.
     */
    record Regex(Pattern pattern, String replacementTemplate) implements ReplacementRule {
    }
}
