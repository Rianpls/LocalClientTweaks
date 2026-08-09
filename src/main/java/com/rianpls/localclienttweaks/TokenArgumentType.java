package com.rianpls.localclienttweaks;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import java.util.Arrays;
import java.util.Collection;

/**
 * Like {@link com.mojang.brigadier.arguments.StringArgumentType#string()},
 * except an unquoted value may contain any non-whitespace characters —
 * Brigadier's unquoted reader only accepts {@code [0-9A-Za-z_.+-]}, which
 * rejects Cyrillic nicknames and words. Quoted values keep Brigadier
 * semantics ("two words", escapes).
 */
public final class TokenArgumentType implements ArgumentType<String> {
    private static final Collection<String> EXAMPLES = Arrays.asList("Steve", "амеба", "\"[VIP] User\"");

    private TokenArgumentType() {
    }

    public static TokenArgumentType token() {
        return new TokenArgumentType();
    }

    public static String getToken(CommandContext<?> context, String name) {
        return context.getArgument(name, String.class);
    }

    @Override
    public String parse(StringReader reader) throws CommandSyntaxException {
        if (reader.canRead() && StringReader.isQuotedStringStart(reader.peek())) {
            return reader.readQuotedString();
        }

        int start = reader.getCursor();
        while (reader.canRead() && !Character.isWhitespace(reader.peek())) {
            reader.skip();
        }
        return reader.getString().substring(start, reader.getCursor());
    }

    @Override
    public Collection<String> getExamples() {
        return EXAMPLES;
    }
}
