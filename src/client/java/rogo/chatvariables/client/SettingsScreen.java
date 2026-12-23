package rogo.chatvariables.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The settings menu, opened from ModMenu. Four tabs: General, Variables, Custom and Advanced.
 * Nothing is saved until you press Done.
 */
public class SettingsScreen extends Screen {
    // colours
    private static final int WHITE = 0xFFFFFFFF;
    private static final int GREY = 0xFFA0A0A0;
    private static final int DARK_GREY = 0xFF808080;
    private static final int GOLD = 0xFFFFAA00;
    private static final int CYAN = 0xFF55FFFF;
    private static final int ERROR = 0xFFFF5555;

    // layout
    private static final int CONTENT_WIDTH = 320;
    private static final int TAB_Y = 26;
    private static final int CONTENT_TOP = 54;
    private static final int SETTING_HEIGHT = 25;
    private static final int HEADER_HEIGHT = 14;
    private static final int CONTROL_WIDTH = 110;

    private enum Tab {
        GENERAL("General"), VARIABLES("Variables"), CUSTOM("Custom"), ADVANCED("Advanced");

        final String label;

        Tab(String label) {
            this.label = label;
        }
    }

    /** Text drawn next to a control: a title, and a short explanation under it. */
    private record Label(int x, int y, String title, String description) {
    }

    /** A gold section heading. */
    private record Header(int x, int y, String text) {
    }

    /** One custom variable while it's being edited. */
    private static final class Row {
        String name;
        String value;

        Row(String name, String value) {
            this.name = name;
            this.value = value;
        }
    }

    private final Screen lastScreen;
    private Tab tab = Tab.GENERAL;

    // values being edited, only written to the config on Done
    private boolean pendingEnabled;
    private VariableStyle pendingStyle;
    private boolean pendingInCommands;
    private ModConfig.CoordinateFormat pendingCoordFormat;
    private boolean pendingCopyWithDimension;
    private boolean pendingShortForms;
    private final Map<String, ModConfig.VariableFormat> pendingFormats = new LinkedHashMap<>();
    private final List<String> builtInNames = new ArrayList<>(Variables.builtIn().keySet());
    private final List<Row> rows = new ArrayList<>();

    // pages for the Variables and Custom tabs
    private int variablesPage = 0;
    private int customPage = 0;

    // rebuilt with the widgets, drawn every frame
    private final List<Label> labels = new ArrayList<>();
    private final List<Header> headers = new ArrayList<>();

    private @Nullable Component errorText;

    /** True after clicking the copy key button: the next key pressed becomes the copy key. */
    private boolean listeningForKey = false;

    public SettingsScreen(Screen lastScreen) {
        super(Component.literal("Chat Variables"));
        this.lastScreen = lastScreen;

        ModConfig config = ModConfig.get();
        this.pendingEnabled = config.enabled;
        this.pendingStyle = config.style;
        this.pendingInCommands = config.replaceInCommands;
        this.pendingCoordFormat = config.coordinateFormat;
        this.pendingCopyWithDimension = config.copyIncludesDimension;
        this.pendingShortForms = config.shortForms;
        for (String name : builtInNames) {
            ModConfig.VariableFormat format = config.variableFormats.get(name);
            pendingFormats.put(name, format == null ? new ModConfig.VariableFormat() : format.copy());
        }
        for (Map.Entry<String, String> entry : config.customVariables.entrySet()) {
            rows.add(new Row(entry.getKey(), entry.getValue()));
        }
    }

    private int left() {
        return this.width / 2 - CONTENT_WIDTH / 2;
    }

    /** Lowest y the content may use, above the Done / Cancel buttons and error line. */
    private int contentBottom() {
        return this.height - 46;
    }

    // ================================================================ building

    @Override
    protected void init() {
        labels.clear();
        headers.clear();

        addTabButtons();

        switch (tab) {
            case GENERAL -> initGeneral();
            case VARIABLES -> initVariables();
            case CUSTOM -> initCustom();
            case ADVANCED -> initAdvanced();
        }

        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> saveAndClose())
                .bounds(this.width / 2 - 154, this.height - 28, 150, 20).build());
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> this.onClose())
                .bounds(this.width / 2 + 4, this.height - 28, 150, 20).build());
    }

    private void addTabButtons() {
        int tabWidth = (CONTENT_WIDTH - 3 * 2) / 4;
        int x = left();
        for (Tab each : Tab.values()) {
            Component text = each == tab
                    ? Component.literal(each.label).withStyle(ChatFormatting.YELLOW)
                    : Component.literal(each.label);
            this.addRenderableWidget(Button.builder(text, button -> switchTab(each))
                    .bounds(x, TAB_Y, tabWidth, 20).build());
            x += tabWidth + 2;
        }
    }

    private void switchTab(Tab newTab) {
        if (tab == newTab) return;
        tab = newTab;
        listeningForKey = false;
        errorText = null;
        this.rebuildWidgets();
    }

    /** A header line. Returns the y below it. */
    private int header(int y, String text) {
        headers.add(new Header(left(), y + 3, text));
        return y + HEADER_HEIGHT;
    }

    /** A setting: title + explanation on the left, the control on the right. Returns the y below it. */
    private int setting(int y, String title, String description, AbstractWidget control) {
        control.setX(left() + CONTENT_WIDTH - CONTROL_WIDTH);
        control.setY(y);
        control.setWidth(CONTROL_WIDTH);
        this.addRenderableWidget(control);
        labels.add(new Label(left(), y, title, description));
        return y + SETTING_HEIGHT;
    }

    private static CycleButton<Boolean> onOff(boolean value, String name, java.util.function.Consumer<Boolean> onChange) {
        return CycleButton.onOffBuilder(value)
                .displayOnlyValue()
                .create(0, 0, CONTROL_WIDTH, 20, Component.literal(name), (button, newValue) -> onChange.accept(newValue));
    }

    // ---------------------------------------------------------------- General

    private void initGeneral() {
        int y = CONTENT_TOP;

        y = header(y, "Basics");
        y = setting(y, "Mod enabled", "Turn all variables on or off",
                onOff(pendingEnabled, "Mod enabled", value -> pendingEnabled = value));

        y = setting(y, "Variable style", "How you type a variable in chat",
                CycleButton.builder((VariableStyle style) -> Component.literal(style.format("xyz")), pendingStyle)
                        .withValues(VariableStyle.values())
                        .displayOnlyValue()
                        .create(0, 0, CONTROL_WIDTH, 20, Component.literal("Variable style"),
                                (button, value) -> pendingStyle = value));

        y = setting(y, "Available in commands", "Works in /msg and other commands",
                onOff(pendingInCommands, "In commands", value -> pendingInCommands = value));

        y = header(y + 4, "Coordinates");
        y = setting(y, "Coordinates", "Whole blocks, or exact decimals",
                CycleButton.builder((ModConfig.CoordinateFormat format) -> Component.literal(
                                format == ModConfig.CoordinateFormat.BLOCK ? "Block" : "Exact"), pendingCoordFormat)
                        .withValues(ModConfig.CoordinateFormat.values())
                        .displayOnlyValue()
                        .create(0, 0, CONTROL_WIDTH, 20, Component.literal("Coordinates"),
                                (button, value) -> pendingCoordFormat = value));

        y = copyKeySetting(y);

        setting(y, "Copy with dimension", "Adds e.g. \"Nether\" to copies",
                onOff(pendingCopyWithDimension, "Copy with dimension", value -> pendingCopyWithDimension = value));
    }

    private static final int RESET_WIDTH = 40;

    /** The copy coordinates key: click and press a key, like in Controls, with a Reset button. */
    private int copyKeySetting(int y) {
        KeyMapping copyKey = ChatVariablesClient.copyCoordinatesKey();
        List<Component> conflicts = copyKey == null ? List.of() : conflictsOf(copyKey);

        Component keyText;
        if (listeningForKey) {
            keyText = Component.literal("> ").withStyle(ChatFormatting.YELLOW)
                    .append(Component.literal(copyKey == null || copyKey.isUnbound() ? "..." : copyKey.getTranslatedKeyMessage().getString())
                            .withStyle(ChatFormatting.WHITE, ChatFormatting.UNDERLINE))
                    .append(Component.literal(" <").withStyle(ChatFormatting.YELLOW));
        } else if (copyKey == null || copyKey.isUnbound()) {
            keyText = Component.literal("Not set").withStyle(ChatFormatting.GRAY);
        } else if (!conflicts.isEmpty()) {
            keyText = Component.literal("[ ").withStyle(ChatFormatting.RED)
                    .append(copyKey.getTranslatedKeyMessage().copy().withStyle(ChatFormatting.RED))
                    .append(Component.literal(" ]").withStyle(ChatFormatting.RED));
        } else {
            keyText = copyKey.getTranslatedKeyMessage();
        }

        int keyWidth = CONTROL_WIDTH - RESET_WIDTH - 4;
        int x = left() + CONTENT_WIDTH - CONTROL_WIDTH;

        Button keyButton = this.addRenderableWidget(Button.builder(keyText, button -> {
            listeningForKey = true;
            this.rebuildWidgets();
        }).bounds(x, y, keyWidth, 20).build());

        if (!conflicts.isEmpty() && !listeningForKey) {
            // hover to see what else uses this key, like in Minecraft's Controls
            Component tooltip = Component.literal("This key is also used for:");
            for (Component conflict : conflicts) {
                tooltip = tooltip.copy().append("\n").append(conflict);
            }
            keyButton.setTooltip(Tooltip.create(tooltip));
        }

        Button reset = this.addRenderableWidget(Button.builder(Component.literal("Reset"), button -> {
            if (copyKey != null) {
                copyKey.setKey(copyKey.getDefaultKey());
                KeyMapping.resetMapping();
                this.minecraft.options.save();
            }
            listeningForKey = false;
            this.rebuildWidgets();
        }).bounds(x + keyWidth + 4, y, RESET_WIDTH, 20).build());
        reset.active = copyKey != null && !copyKey.isDefault();

        String description;
        if (listeningForKey) description = "Press a key. Esc clears it";
        else if (!conflicts.isEmpty()) description = "Also used by another key bind";
        else description = "Copies where you are";

        labels.add(new Label(left(), y, "Copy coordinates key", description));
        return y + SETTING_HEIGHT;
    }

    /** Names of other key binds that use the same key. */
    private List<Component> conflictsOf(KeyMapping key) {
        List<Component> conflicts = new ArrayList<>();
        if (key.isUnbound()) return conflicts;
        for (KeyMapping other : this.minecraft.options.keyMappings) {
            if (other != key && key.same(other)) {
                conflicts.add(Component.translatable(other.getName()));
            }
        }
        return conflicts;
    }

    // ---------------------------------------------------------------- Variables

    private static final int VAR_ROW = 22;
    private static final int VAR_NAME_WIDTH = 90;
    private static final int VAR_MODE_WIDTH = 70;

    private int variablesListTop() {
        return CONTENT_TOP + 12;
    }

    private int variablesPerPage() {
        return Math.max(1, (contentBottom() - 24 - variablesListTop()) / VAR_ROW);
    }

    private int variablesPageCount() {
        return Math.max(1, (builtInNames.size() + variablesPerPage() - 1) / variablesPerPage());
    }

    private int variablesTextX() {
        return left() + VAR_NAME_WIDTH + 4 + VAR_MODE_WIDTH + 4;
    }

    private void initVariables() {
        variablesPage = Math.min(variablesPage, variablesPageCount() - 1);
        int first = variablesPage * variablesPerPage();
        int last = Math.min(builtInNames.size(), first + variablesPerPage());

        for (int i = first; i < last; i++) {
            String name = builtInNames.get(i);
            ModConfig.VariableFormat format = pendingFormats.get(name);
            int y = variablesListTop() + (i - first) * VAR_ROW;

            this.addRenderableWidget(CycleButton.builder(SettingsScreen::modeLabel, format.mode)
                    .withValues(ModConfig.FormatMode.values())
                    .displayOnlyValue()
                    .create(left() + VAR_NAME_WIDTH + 4, y, VAR_MODE_WIDTH, 20, Component.literal("Format"),
                            (button, value) -> {
                                format.mode = value;
                                this.rebuildWidgets(); // show or hide the custom text box
                            }));

            if (format.mode == ModConfig.FormatMode.CUSTOM) {
                EditBox box = new EditBox(this.font, variablesTextX(), y,
                        left() + CONTENT_WIDTH - variablesTextX(), 20, Component.literal("Custom text"));
                box.setMaxLength(200);
                box.setValue(format.custom);
                box.setHint(Component.literal("My ping: {}   ({} = value)"));
                box.setResponder(value -> format.custom = value);
                this.addRenderableWidget(box);
            }
        }

        addPageButtons(variablesPage, variablesPageCount(), page -> variablesPage = page);
    }

    private static Component modeLabel(ModConfig.FormatMode mode) {
        return Component.literal(switch (mode) {
            case VALUE -> "Value";
            case SENTENCE -> "Sentence";
            case CUSTOM -> "Custom";
        });
    }

    // ---------------------------------------------------------------- Custom

    private static final int CUSTOM_ROW = 24;
    private static final int CUSTOM_NAME_WIDTH = 90;
    private static final int CUSTOM_DELETE_WIDTH = 20;
    private static final int CUSTOM_VALUE_WIDTH = CONTENT_WIDTH - CUSTOM_NAME_WIDTH - CUSTOM_DELETE_WIDTH - 8;

    private int customListTop() {
        return CONTENT_TOP + 14;
    }

    private int customPerPage() {
        return Math.max(1, (contentBottom() - 24 - customListTop()) / CUSTOM_ROW);
    }

    private int customPageCount() {
        return Math.max(1, (rows.size() + customPerPage() - 1) / customPerPage());
    }

    private void initCustom() {
        customPage = Math.min(customPage, customPageCount() - 1);
        int first = customPage * customPerPage();
        int last = Math.min(rows.size(), first + customPerPage());
        int left = left();

        for (int i = first; i < last; i++) {
            Row row = rows.get(i);
            int y = customListTop() + (i - first) * CUSTOM_ROW;

            EditBox nameBox = new EditBox(this.font, left, y, CUSTOM_NAME_WIDTH, 20, Component.literal("Name"));
            nameBox.setMaxLength(32);
            nameBox.setValue(row.name);
            nameBox.setHint(Component.literal("name"));
            nameBox.setResponder(value -> {
                row.name = value;
                errorText = null;
            });
            this.addRenderableWidget(nameBox);

            EditBox valueBox = new EditBox(this.font, left + CUSTOM_NAME_WIDTH + 4, y, CUSTOM_VALUE_WIDTH, 20,
                    Component.literal("Text"));
            valueBox.setMaxLength(256);
            valueBox.setValue(row.value);
            valueBox.setHint(Component.literal("text it turns into"));
            valueBox.setResponder(value -> {
                row.value = value;
                errorText = null;
            });
            this.addRenderableWidget(valueBox);

            this.addRenderableWidget(Button.builder(Component.literal("✕"), button -> {
                rows.remove(row);
                errorText = null;
                this.rebuildWidgets();
            }).bounds(left + CONTENT_WIDTH - CUSTOM_DELETE_WIDTH, y, CUSTOM_DELETE_WIDTH, 20).build());
        }

        this.addRenderableWidget(Button.builder(Component.literal("+ Add variable"), button -> {
            rows.add(new Row("", ""));
            customPage = customPageCount() - 1; // jump to the page with the new row
            errorText = null;
            this.rebuildWidgets();
        }).bounds(left, pageButtonsY(), 110, 20).build());

        addPageButtons(customPage, customPageCount(), page -> customPage = page);
    }

    // ---------------------------------------------------------------- Advanced

    private void initAdvanced() {
        setting(CONTENT_TOP, "Short forms", "Use .value or .sentence in chat",
                onOff(pendingShortForms, "Short forms", value -> pendingShortForms = value));
    }

    // ---------------------------------------------------------------- paging

    private int pageButtonsY() {
        return contentBottom() - 22;
    }

    private void addPageButtons(int page, int pageCount, java.util.function.IntConsumer setPage) {
        if (pageCount <= 1) return;
        int right = left() + CONTENT_WIDTH;

        Button prev = this.addRenderableWidget(Button.builder(Component.literal("<"), button -> {
            setPage.accept(page - 1);
            this.rebuildWidgets();
        }).bounds(right - 66, pageButtonsY(), 20, 20).build());
        prev.active = page > 0;

        Button next = this.addRenderableWidget(Button.builder(Component.literal(">"), button -> {
            setPage.accept(page + 1);
            this.rebuildWidgets();
        }).bounds(right - 20, pageButtonsY(), 20, 20).build());
        next.active = page < pageCount - 1;
    }

    private void drawPageNumber(GuiGraphicsExtractor graphics, int page, int pageCount) {
        if (pageCount <= 1) return;
        graphics.centeredText(this.font, Component.literal((page + 1) + "/" + pageCount),
                left() + CONTENT_WIDTH - 33, pageButtonsY() + 6, GREY);
    }

    // ================================================================ copy key

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (listeningForKey) {
            KeyMapping copyKey = ChatVariablesClient.copyCoordinatesKey();
            if (copyKey != null) {
                // Esc clears the key, like in Minecraft's own Controls screen
                copyKey.setKey(event.isEscape() ? InputConstants.UNKNOWN : InputConstants.getKey(event));
                KeyMapping.resetMapping();
                this.minecraft.options.save();
            }
            listeningForKey = false;
            this.rebuildWidgets();
            return true;
        }
        return super.keyPressed(event);
    }

    // ================================================================ drawing

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.lastScreen);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        int left = left();

        graphics.centeredText(this.font, this.title, this.width / 2, 10, WHITE);

        // underline under the open tab
        int tabWidth = (CONTENT_WIDTH - 3 * 2) / 4;
        int tabX = left + tab.ordinal() * (tabWidth + 2);
        graphics.fill(tabX + 4, TAB_Y + 21, tabX + tabWidth - 4, TAB_Y + 23, 0xFFFFFF55);

        for (Header header : headers) {
            graphics.text(this.font, Component.literal(header.text()), header.x(), header.y(), GOLD);
        }
        for (Label label : labels) {
            graphics.text(this.font, Component.literal(label.title()), label.x(), label.y() + 1, WHITE);
            graphics.text(this.font, Component.literal(label.description()), label.x(), label.y() + 12, DARK_GREY);
        }

        switch (tab) {
            case VARIABLES -> drawVariables(graphics);
            case CUSTOM -> drawCustom(graphics);
            case ADVANCED -> drawAdvanced(graphics);
            default -> {
            }
        }

        if (errorText != null) {
            graphics.centeredText(this.font, errorText, this.width / 2, this.height - 42, ERROR);
        }
    }

    private void drawVariables(GuiGraphicsExtractor graphics) {
        graphics.text(this.font, Component.literal("How each variable is written when you send it"),
                left(), CONTENT_TOP, DARK_GREY);

        int first = variablesPage * variablesPerPage();
        int last = Math.min(builtInNames.size(), first + variablesPerPage());
        int previewWidth = left() + CONTENT_WIDTH - variablesTextX() - 2;

        for (int i = first; i < last; i++) {
            String name = builtInNames.get(i);
            ModConfig.VariableFormat format = pendingFormats.get(name);
            int y = variablesListTop() + (i - first) * VAR_ROW;

            String label = this.font.plainSubstrByWidth(pendingStyle.format(name), VAR_NAME_WIDTH);
            graphics.text(this.font, Component.literal(label), left() + 1, y + 6, CYAN);

            // live preview (the custom text box takes this spot when Custom is chosen)
            if (format.mode != ModConfig.FormatMode.CUSTOM) {
                String value = Variables.rawValue(name);
                String preview = value == null ? "- (join a world to see it)" : "→ " + Variables.applyFormat(name, value, format);
                graphics.text(this.font, Component.literal(this.font.plainSubstrByWidth(preview, previewWidth)),
                        variablesTextX() + 2, y + 6, GREY);
            }
        }
        drawPageNumber(graphics, variablesPage, variablesPageCount());
    }

    private void drawCustom(GuiGraphicsExtractor graphics) {
        graphics.text(this.font, Component.literal("Your own variables, e.g. " + pendingStyle.format("discord") + " → Rogo_2"),
                left(), CONTENT_TOP, DARK_GREY);
        if (rows.isEmpty()) {
            graphics.text(this.font, Component.literal("None yet. Click \"+ Add variable\" to make one."),
                    left(), customListTop() + 6, GREY);
        }
        drawPageNumber(graphics, customPage, customPageCount());
    }

    private void drawAdvanced(GuiGraphicsExtractor graphics) {
        // a small dark example box under the setting
        int top = CONTENT_TOP + SETTING_HEIGHT + 4;
        graphics.fill(left(), top, left() + CONTENT_WIDTH, top + 30, 0x66000000);
        graphics.text(this.font, Component.literal(pendingStyle.format("totems.value")), left() + 6, top + 5, CYAN);
        graphics.text(this.font, Component.literal("→ 7"), left() + 130, top + 5, GREY);
        graphics.text(this.font, Component.literal(pendingStyle.format("totems.sentence")), left() + 6, top + 17, CYAN);
        graphics.text(this.font, Component.literal("→ I have 7 totems"), left() + 130, top + 17, GREY);
    }

    // ================================================================ saving

    private void saveAndClose() {
        Map<String, String> custom = new LinkedHashMap<>();
        Set<String> seen = new HashSet<>();

        for (int i = 0; i < rows.size(); i++) {
            Row row = rows.get(i);
            String name = row.name.trim().toLowerCase(Locale.ROOT);
            String value = row.value;
            int rowNumber = i + 1;

            if (name.isEmpty() && value.isBlank()) continue; // empty row, just skip it
            if (name.isEmpty()) {
                showError("Variable " + rowNumber + " has no name.", i);
                return;
            }
            if (!Variables.NAME_PATTERN.matcher(name).matches()) {
                showError("\"" + name + "\": only letters, numbers and _ allowed.", i);
                return;
            }
            if (Variables.isBuiltIn(name)) {
                showError("\"" + name + "\" is a built-in variable, pick another name.", i);
                return;
            }
            if (!seen.add(name)) {
                showError("\"" + name + "\" is used twice.", i);
                return;
            }
            custom.put(name, value);
        }

        Map<String, ModConfig.VariableFormat> formats = new LinkedHashMap<>();
        for (Map.Entry<String, ModConfig.VariableFormat> entry : pendingFormats.entrySet()) {
            // only store the ones that aren't the default, keeps the config file tidy
            ModConfig.VariableFormat format = entry.getValue();
            if (format.mode != ModConfig.FormatMode.VALUE || !format.custom.isEmpty()) {
                formats.put(entry.getKey(), format);
            }
        }

        ModConfig config = ModConfig.get();
        config.enabled = pendingEnabled;
        config.style = pendingStyle;
        config.replaceInCommands = pendingInCommands;
        config.coordinateFormat = pendingCoordFormat;
        config.copyIncludesDimension = pendingCopyWithDimension;
        config.customVariables = custom;
        config.shortForms = pendingShortForms;
        config.variableFormats = formats;
        ModConfig.save();
        this.onClose();
    }

    /** Shows the error on the Custom tab, on the page with the broken row. */
    private void showError(String message, int rowIndex) {
        tab = Tab.CUSTOM;
        customPage = rowIndex / customPerPage();
        this.rebuildWidgets();
        errorText = Component.literal(message);
    }
}
