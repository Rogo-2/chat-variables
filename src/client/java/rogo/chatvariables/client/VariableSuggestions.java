package rogo.chatvariables.client;

import com.mojang.brigadier.suggestion.Suggestions;
import com.mojang.brigadier.suggestion.SuggestionsBuilder;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;

/**
 * Works out which variables to suggest while typing in chat.
 */
public final class VariableSuggestions {
    private static final Pattern NAME_CHARS = Pattern.compile("[A-Za-z0-9_]*(?:\\.[A-Za-z0-9_]*)?");

    private VariableSuggestions() {
    }

    /** What to do with the suggestions. */
    public record Result(CompletableFuture<Suggestions> suggestions, boolean showNow) {
    }

    /**
     * Checks the text right before the cursor. If it looks like the start of a variable
     * (e.g. "<he"), returns matching variables. Otherwise null, and vanilla behaves as usual.
     */
    public static @Nullable Result suggest(String text, int cursor) {
        ModConfig config = ModConfig.get();
        if (!config.enabled) return null;

        String before = text.substring(0, Math.max(0, Math.min(cursor, text.length())));
        String prefix = config.style.prefix;
        int start = before.lastIndexOf(prefix);
        if (start < 0) return null;

        // "\<xyz>" means the player wants it literally
        if (start > 0 && before.charAt(start - 1) == '\\') return null;

        // only letters, numbers and _ between the opening character and the cursor
        String typed = before.substring(start + prefix.length());
        if (!NAME_CHARS.matcher(typed).matches()) return null;

        // for styles like %xyz% or :xyz:, the % right after a finished variable is a closing one
        if (!config.style.suffix.isEmpty() && config.style.suffix.equals(prefix)
                && endsWithOpenVariable(before.substring(0, start), prefix)) {
            return null;
        }

        String lowerTyped = typed.toLowerCase(Locale.ROOT);
        SuggestionsBuilder builder = new SuggestionsBuilder(before, start);
        int count = 0;

        // "<totems." -> suggest <totems.value> and <totems.sentence> (Advanced: short forms)
        int dot = lowerTyped.indexOf('.');
        if (dot >= 0) {
            String base = lowerTyped.substring(0, dot);
            String formTyped = lowerTyped.substring(dot + 1);
            if (!config.shortForms || !Variables.isBuiltIn(base)) return null;
            for (String form : new String[]{"value", "sentence"}) {
                if (form.startsWith(formTyped)) {
                    String full = base + "." + form;
                    builder.suggest(config.style.format(full), preview(Variables.resolve(full)));
                    count++;
                }
            }
            return count == 0 ? null : new Result(builder.buildFuture(), true);
        }

        for (String name : Variables.builtIn().keySet()) {
            if (name.startsWith(lowerTyped)) {
                builder.suggest(config.style.format(name), preview(Variables.resolve(name)));
                count++;
            }
        }
        for (Map.Entry<String, String> entry : config.customVariables.entrySet()) {
            if (entry.getKey().startsWith(lowerTyped)) {
                builder.suggest(config.style.format(entry.getKey()), preview(entry.getValue()));
                count++;
            }
        }

        if (count == 0) return null;

        // Pop up automatically once at least one letter is typed ("<h").
        // With only "<" typed, the list is ready but only opens with Tab, so "<3" doesn't flash a popup.
        return new Result(builder.buildFuture(), !typed.isEmpty());
    }

    private static boolean endsWithOpenVariable(String textBefore, String prefix) {
        int previous = textBefore.lastIndexOf(prefix);
        if (previous < 0) return false;
        return NAME_CHARS.matcher(textBefore.substring(previous + prefix.length())).matches()
                && previous + prefix.length() < textBefore.length();
    }

    /** Shown when a suggestion is hovered: what the variable turns into right now. */
    private static Component preview(@Nullable String value) {
        return Component.literal("→ " + (value == null ? "-" : value));
    }
}
