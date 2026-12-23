package rogo.chatvariables.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;
import java.util.Map;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

public class ChatVariablesClient implements ClientModInitializer {
    public static final String MOD_ID = "chat-variables";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    /** Minecraft's limit for a single chat message. */
    private static final int MAX_CHAT_LENGTH = 256;

    private static KeyMapping copyCoordinatesKey;

    /** The copy coordinates key, for showing it in the settings. Null before the mod has loaded. */
    public static KeyMapping copyCoordinatesKey() {
        return copyCoordinatesKey;
    }

    @Override
    public void onInitializeClient() {
        ModConfig.load();
        registerMessageHooks();
        MessageHistory.register();
        registerCopyKey();
        registerCommands();
    }

    // ------------------------------------------------------------- replacing

    private static void registerMessageHooks() {
        // normal chat messages
        ClientSendMessageEvents.MODIFY_CHAT.register(message -> {
            String replaced = VariableReplacer.replace(message);
            if (replaced.length() > MAX_CHAT_LENGTH) {
                replaced = replaced.substring(0, MAX_CHAT_LENGTH);
                warn("Message was too long after filling in variables, so it was cut to "
                        + MAX_CHAT_LENGTH + " characters.");
            }
            MessageHistory.recordChat(replaced);
            return replaced;
        });

        // commands like "msg Steve <xyz>" (without the slash)
        ClientSendMessageEvents.MODIFY_COMMAND.register(command -> {
            // leave our own commands alone, so "/chatvariables set home <xyz>" stays literal
            if (command.toLowerCase(Locale.ROOT).startsWith("chatvariables")) return command;
            String result = ModConfig.get().replaceInCommands ? VariableReplacer.replace(command) : command;
            MessageHistory.recordCommand(result);
            return result;
        });
    }

    // ------------------------------------------------------------- copy key

    private static void registerCopyKey() {
        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main"));

        copyCoordinatesKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.chat-variables.copy_coordinates",
                InputConstants.Type.KEYBOARD,
                InputConstants.UNKNOWN.getValue(), // no default key: players choose one in Controls
                category));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (copyCoordinatesKey.consumeClick()) {
                if (client.player == null) continue;
                String coords = Variables.coordinates(ModConfig.get().copyIncludesDimension);
                if (coords == null) continue;
                client.keyboardHandler.setClipboard(coords);
                client.player.sendOverlayMessage(Component.literal("Copied coordinates: " + coords)
                        .withStyle(ChatFormatting.GREEN));
            }
        });
    }

    // ------------------------------------------------------------- commands

    private static void registerCommands() {
        SuggestionProvider<FabricClientCommandSource> customNames = (ctx, builder) -> {
            String typed = builder.getRemainingLowerCase();
            for (String name : ModConfig.get().customVariables.keySet()) {
                if (name.startsWith(typed)) builder.suggest(name);
            }
            return builder.buildFuture();
        };

        SuggestionProvider<FabricClientCommandSource> styles = (ctx, builder) -> {
            for (VariableStyle style : VariableStyle.values()) {
                String example = style.format("xyz");
                if (example.startsWith(builder.getRemaining())) builder.suggest(example);
            }
            return builder.buildFuture();
        };

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
                literal("chatvariables")
                        // /chatvariables -> list everything
                        .executes(ctx -> listVariables(ctx.getSource()))

                        // /chatvariables set <name> <text>
                        .then(literal("set")
                                .then(argument("name", StringArgumentType.word())
                                        .suggests(customNames)
                                        .then(argument("text", StringArgumentType.greedyString())
                                                .executes(ctx -> setVariable(ctx.getSource(),
                                                        StringArgumentType.getString(ctx, "name"),
                                                        StringArgumentType.getString(ctx, "text"))))))

                        // /chatvariables remove <name>
                        .then(literal("remove")
                                .then(argument("name", StringArgumentType.word())
                                        .suggests(customNames)
                                        .executes(ctx -> removeVariable(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "name")))))

                        // /chatvariables style <xyz>
                        .then(literal("style")
                                .then(argument("style", StringArgumentType.greedyString())
                                        .suggests(styles)
                                        .executes(ctx -> setStyle(ctx.getSource(),
                                                StringArgumentType.getString(ctx, "style")))))

                        // /chatvariables toggle
                        .then(literal("toggle")
                                .executes(ctx -> {
                                    ModConfig config = ModConfig.get();
                                    config.enabled = !config.enabled;
                                    ModConfig.save();
                                    ctx.getSource().sendFeedback(Component.literal(
                                            "Chat Variables: " + (config.enabled ? "ON" : "OFF")));
                                    return 1;
                                }))
        ));
    }

    private static int listVariables(FabricClientCommandSource source) {
        ModConfig config = ModConfig.get();
        source.sendFeedback(Component.literal("Chat Variables")
                .withStyle(ChatFormatting.GOLD)
                .append(Component.literal(config.enabled ? "  (on)" : "  (off)").withStyle(ChatFormatting.GRAY)));

        for (String name : Variables.builtIn().keySet()) {
            source.sendFeedback(variableLine(name, Variables.resolve(name)));
        }

        if (!config.customVariables.isEmpty()) {
            source.sendFeedback(Component.literal("Your variables:").withStyle(ChatFormatting.GOLD));
            for (Map.Entry<String, String> entry : config.customVariables.entrySet()) {
                source.sendFeedback(variableLine(entry.getKey(), entry.getValue()));
            }
        }

        source.sendFeedback(Component.literal("Click a variable to put it in chat. Commands: set, remove, style, toggle")
                .withStyle(ChatFormatting.GRAY));
        return 1;
    }

    /** "<xyz> → 103 64 -1034", clickable to put the variable into the chat box. */
    private static Component variableLine(String name, String value) {
        String formatted = ModConfig.get().style.format(name);
        MutableComponent variable = Component.literal(formatted)
                .withStyle(ChatFormatting.AQUA)
                .withStyle(s -> s
                        .withClickEvent(new ClickEvent.SuggestCommand(formatted))
                        .withHoverEvent(new HoverEvent.ShowText(Component.literal("Click to use"))));
        return Component.literal(" ").append(variable)
                .append(Component.literal(" → ").withStyle(ChatFormatting.DARK_GRAY))
                .append(Component.literal(value == null ? "-" : value).withStyle(ChatFormatting.WHITE));
    }

    private static int setVariable(FabricClientCommandSource source, String rawName, String text) {
        String name = rawName.toLowerCase(Locale.ROOT);
        if (!Variables.NAME_PATTERN.matcher(name).matches()) {
            source.sendError(Component.literal("Names can only use letters, numbers and _ (max 32)."));
            return 0;
        }
        if (Variables.isBuiltIn(name)) {
            source.sendError(Component.literal(ModConfig.get().style.format(name) + " is a built-in variable, pick another name."));
            return 0;
        }
        ModConfig.get().customVariables.put(name, text);
        ModConfig.save();
        source.sendFeedback(Component.literal("Saved ").append(variableLine(name, text)));
        return 1;
    }

    private static int removeVariable(FabricClientCommandSource source, String rawName) {
        String name = rawName.toLowerCase(Locale.ROOT);
        if (ModConfig.get().customVariables.remove(name) == null) {
            source.sendError(Component.literal("You don't have a variable called " + name + "."));
            return 0;
        }
        ModConfig.save();
        source.sendFeedback(Component.literal("Removed " + ModConfig.get().style.format(name)));
        return 1;
    }

    private static int setStyle(FabricClientCommandSource source, String input) {
        VariableStyle style = VariableStyle.fromInput(input);
        if (style == null) {
            source.sendError(Component.literal("Unknown style. Try one of the suggestions, like <xyz> or {xyz}."));
            return 0;
        }
        ModConfig.get().style = style;
        ModConfig.save();
        source.sendFeedback(Component.literal("Variables now look like " + style.format("xyz")));
        return 1;
    }

    private static void warn(String text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.YELLOW));
        }
    }
}
