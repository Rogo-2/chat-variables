package rogo.chatvariables.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Settings, stored in .minecraft/config/chat-variables.json
 */
public class ModConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("chat-variables.json");
    private static ModConfig instance;

    public enum CoordinateFormat {
        /** 103 64 -1034 */
        BLOCK,
        /** 103.52 64.00 -1034.31 */
        EXACT
    }

    /** Turn the whole mod on or off. */
    public boolean enabled = true;
    /** How variables are written, e.g. <xyz> or {xyz}. */
    public VariableStyle style = VariableStyle.ANGLE;
    /** Also replace variables in commands like /msg. */
    public boolean replaceInCommands = true;
    /** How coordinates look in <xyz> and when copied. */
    public CoordinateFormat coordinateFormat = CoordinateFormat.BLOCK;
    /** Add the dimension when copying coordinates with the key, e.g. "103 64 -1034 (Nether)". */
    public boolean copyIncludesDimension = false;
    /** The player's own variables, e.g. discord -> Rogo_2 */
    public Map<String, String> customVariables = new LinkedHashMap<>();
    /** How each built-in variable is written: just the value, a sentence, or the player's own text. */
    public Map<String, VariableFormat> variableFormats = new LinkedHashMap<>();
    /** Advanced: also allow <name.value> and <name.sentence>. */
    public boolean shortForms = false;

    public enum FormatMode {
        /** 7 */
        VALUE,
        /** I have 7 totems */
        SENTENCE,
        /** the player's own text, {} = the value */
        CUSTOM
    }

    public static class VariableFormat {
        public FormatMode mode = FormatMode.VALUE;
        /** Only used with CUSTOM, e.g. "Totems left: {}" */
        public String custom = "";

        public VariableFormat() {
        }

        public VariableFormat(FormatMode mode, String custom) {
            this.mode = mode;
            this.custom = custom;
        }

        public VariableFormat copy() {
            return new VariableFormat(mode, custom);
        }
    }

    /** The format for a built-in variable (Value if never changed). */
    public VariableFormat formatOf(String name) {
        VariableFormat format = variableFormats.get(name);
        return format == null ? new VariableFormat() : format;
    }

    public static ModConfig get() {
        if (instance == null) load();
        return instance;
    }

    public static void load() {
        if (Files.exists(PATH)) {
            try (Reader reader = Files.newBufferedReader(PATH)) {
                instance = GSON.fromJson(reader, ModConfig.class);
            } catch (Exception e) {
                ChatVariablesClient.LOGGER.warn("Couldn't read config, using defaults", e);
            }
        }
        if (instance == null) instance = new ModConfig();
        // fill in anything missing from older or hand-edited config files
        if (instance.style == null) instance.style = VariableStyle.ANGLE;
        if (instance.coordinateFormat == null) instance.coordinateFormat = CoordinateFormat.BLOCK;
        if (instance.customVariables == null) instance.customVariables = new LinkedHashMap<>();
        if (instance.variableFormats == null) instance.variableFormats = new LinkedHashMap<>();
        instance.variableFormats.values().removeIf(f -> f == null);
        for (VariableFormat format : instance.variableFormats.values()) {
            if (format.mode == null) format.mode = FormatMode.VALUE;
            if (format.custom == null) format.custom = "";
        }
        save();
    }

    public static void save() {
        try {
            Files.createDirectories(PATH.getParent());
            try (Writer writer = Files.newBufferedWriter(PATH)) {
                GSON.toJson(get(), writer);
            }
        } catch (IOException e) {
            ChatVariablesClient.LOGGER.warn("Couldn't save config", e);
        }
    }
}
