package rogo.chatvariables.client;

import java.util.regex.Matcher;

/**
 * Turns "I'm at <xyz>" into "I'm at 103 64 -1034".
 * Unknown names are left exactly as typed, and "\<xyz>" sends "<xyz>" literally.
 */
public final class VariableReplacer {
    private VariableReplacer() {
    }

    public static String replace(String message) {
        ModConfig config = ModConfig.get();
        if (!config.enabled || message.isEmpty()) return message;

        Matcher matcher = config.style.pattern().matcher(message);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            boolean escaped = matcher.group(1) != null;
            String value = Variables.resolve(matcher.group(2));

            String replacement;
            if (value == null) {
                replacement = matcher.group();                // unknown -> keep as typed
            } else if (escaped) {
                replacement = matcher.group().substring(1);   // "\<xyz>" -> "<xyz>"
            } else {
                replacement = value;                          // "<xyz>" -> "103 64 -1034"
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(replacement));
        }
        matcher.appendTail(result);
        return result.toString();
    }
}
