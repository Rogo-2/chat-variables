package rogo.chatvariables.client;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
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
 * The settings menu, opened from ModMenu.
 * Nothing is saved until you press Done.
 */
public class SettingsScreen extends Screen {
    private static final int LABEL_COLOR = -6250336; // vanilla's grey label color
    private static final int HINT_COLOR = 0xFF808080;
    private static final int ERROR_COLOR = 0xFFFF5555;

    private static final int ROW_HEIGHT = 24;
    private static final int LIST_TOP = 156;
    private static final int NAME_WIDTH = 90;
    private static final int VALUE_WIDTH = 180;
    private static final int DELETE_WIDTH = 20;
    private static final int GAP = 4;
    private static final int TOTAL_WIDTH = NAME_WIDTH + GAP + VALUE_WIDTH + GAP + DELETE_WIDTH;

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

    // values being edited, only written to the config on Done
    private boolean pendingEnabled;
    private VariableStyle pendingStyle;
    private boolean pendingInCommands;
    private ModConfig.CoordinateFormat pendingCoordFormat;
    private boolean pendingCopyWithDimension;
    private boolean pendingShortForms;
    private final Map<String, ModConfig.VariableFormat> pendingFormats = new LinkedHashMap<>();
    private final List<Row> rows = new ArrayList<>();

    private int page = 0;
    private @Nullable Component errorText;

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
        for (Map.Entry<String, ModConfig.VariableFormat> entry : config.variableFormats.entrySet()) {
            pendingFormats.put(entry.getKey(), entry.getValue().copy());
        }
        for (Map.Entry<String, String> entry : config.customVariables.entrySet()) {
            rows.add(new Row(entry.getKey(), entry.getValue()));
        }
    }

    private int rowsPerPage() {
        return Math.max(1, (this.height - LIST_TOP - 60) / ROW_HEIGHT);
    }

    private int pageCount() {
        return Math.max(1, (rows.size() + rowsPerPage() - 1) / rowsPerPage());
    }

    @Override
    protected void init() {
        int left = this.width / 2 - 152;
        int right = this.width / 2 + 2;

        // ---- general settings (two columns)
        this.addRenderableWidget(CycleButton.onOffBuilder(pendingEnabled)
                .create(left, 32, 150, 20, Component.literal("Mod enabled"),
                        (button, value) -> pendingEnabled = value));

        this.addRenderableWidget(CycleButton.builder((VariableStyle style) -> Component.literal(style.format("xyz")), pendingStyle)
                .withValues(VariableStyle.values())
                .create(right, 32, 150, 20, Component.literal("Variable style"),
                        (button, value) -> pendingStyle = value));

        this.addRenderableWidget(CycleButton.onOffBuilder(pendingInCommands)
                .create(left, 56, 150, 20, Component.literal("In commands"),
                        (button, value) -> pendingInCommands = value));

        this.addRenderableWidget(CycleButton.builder(
                        (ModConfig.CoordinateFormat format) -> Component.literal(
                                format == ModConfig.CoordinateFormat.BLOCK ? "Block" : "Exact"),
                        pendingCoordFormat)
                .withValues(ModConfig.CoordinateFormat.values())
                .create(right, 56, 150, 20, Component.literal("Coordinates"),
                        (button, value) -> pendingCoordFormat = value));

        this.addRenderableWidget(CycleButton.onOffBuilder(pendingCopyWithDimension)
                .create(left, 80, 304, 20, Component.literal("Copied coordinates include dimension"),
                        (button, value) -> pendingCopyWithDimension = value));

        // ---- variable formats page + advanced
        this.addRenderableWidget(Button.builder(Component.literal("Variable formats..."),
                        button -> this.minecraft.gui.setScreen(new VariableFormatsScreen(this, pendingFormats)))
                .bounds(left, 104, 150, 20).build());

        this.addRenderableWidget(CycleButton.onOffBuilder(pendingShortForms)
                .create(right, 104, 150, 20, Component.literal("Short forms"),
                        (button, value) -> pendingShortForms = value));

        // ---- custom variables (one page at a time)
        page = Math.min(page, pageCount() - 1);
        int listLeft = this.width / 2 - TOTAL_WIDTH / 2;
        int first = page * rowsPerPage();
        int last = Math.min(rows.size(), first + rowsPerPage());

        for (int i = first; i < last; i++) {
            Row row = rows.get(i);
            int y = LIST_TOP + (i - first) * ROW_HEIGHT;

            EditBox nameBox = new EditBox(this.font, listLeft, y, NAME_WIDTH, 20, Component.literal("Name"));
            nameBox.setMaxLength(32);
            nameBox.setValue(row.name);
            nameBox.setHint(Component.literal("name"));
            nameBox.setResponder(value -> {
                row.name = value;
                errorText = null;
            });
            this.addRenderableWidget(nameBox);

            EditBox valueBox = new EditBox(this.font, listLeft + NAME_WIDTH + GAP, y, VALUE_WIDTH, 20, Component.literal("Text"));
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
            }).bounds(listLeft + NAME_WIDTH + GAP + VALUE_WIDTH + GAP, y, DELETE_WIDTH, 20).build());
        }

        // ---- add + page buttons under the list
        int controlsY = LIST_TOP + rowsPerPage() * ROW_HEIGHT + 2;

        this.addRenderableWidget(Button.builder(Component.literal("+ Add variable"), button -> {
            rows.add(new Row("", ""));
            page = pageCount() - 1; // jump to the page with the new row
            errorText = null;
            this.rebuildWidgets();
        }).bounds(listLeft, controlsY, 120, 20).build());

        if (pageCount() > 1) {
            Button prev = this.addRenderableWidget(Button.builder(Component.literal("<"), button -> {
                page--;
                this.rebuildWidgets();
            }).bounds(listLeft + TOTAL_WIDTH - 66, controlsY, 20, 20).build());
            prev.active = page > 0;

            Button next = this.addRenderableWidget(Button.builder(Component.literal(">"), button -> {
                page++;
                this.rebuildWidgets();
            }).bounds(listLeft + TOTAL_WIDTH - 20, controlsY, 20, 20).build());
            next.active = page < pageCount() - 1;
        }

        // ---- Done / Cancel
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> saveAndClose())
                .bounds(this.width / 2 - 154, this.height - 28, 150, 20).build());
        this.addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, button -> this.onClose())
                .bounds(this.width / 2 + 4, this.height - 28, 150, 20).build());
    }

    @Override
    public void onClose() {
        this.minecraft.gui.setScreen(this.lastScreen);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics) {
        super.extractRenderState(graphics);
        int listLeft = this.width / 2 - TOTAL_WIDTH / 2;

        graphics.centeredText(this.font, this.title, this.width / 2, 12, -1);
        graphics.text(this.font, Component.literal("Your variables"), listLeft + 1, LIST_TOP - 12, LABEL_COLOR);
        if (pendingShortForms) {
            graphics.text(this.font, Component.literal("Advanced: " + pendingStyle.format("xyz.value") + " and "
                    + pendingStyle.format("xyz.sentence") + " work too"), this.width / 2 - 151, 130, HINT_COLOR);
        }

        if (rows.isEmpty()) {
            graphics.text(this.font, Component.literal("None yet. Click \"+ Add variable\" to make one."),
                    listLeft + 1, LIST_TOP + 6, HINT_COLOR);
        }

        if (pageCount() > 1) {
            int controlsY = LIST_TOP + rowsPerPage() * ROW_HEIGHT + 2;
            String pageText = (page + 1) + "/" + pageCount();
            graphics.centeredText(this.font, Component.literal(pageText), listLeft + TOTAL_WIDTH - 33, controlsY + 6, LABEL_COLOR);
        }

        if (errorText != null) {
            graphics.centeredText(this.font, errorText, this.width / 2, this.height - 42, ERROR_COLOR);
        }
    }

    // ---------------------------------------------------------------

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

        ModConfig config = ModConfig.get();
        config.enabled = pendingEnabled;
        config.style = pendingStyle;
        config.replaceInCommands = pendingInCommands;
        config.coordinateFormat = pendingCoordFormat;
        config.copyIncludesDimension = pendingCopyWithDimension;
        config.customVariables = custom;
        config.shortForms = pendingShortForms;
        config.variableFormats = new LinkedHashMap<>(pendingFormats);
        ModConfig.save();
        this.onClose();
    }

    /** Shows the error and jumps to the page with the broken row. */
    private void showError(String message, int rowIndex) {
        int targetPage = rowIndex / rowsPerPage();
        if (targetPage != page) {
            page = targetPage;
            this.rebuildWidgets();
        }
        errorText = Component.literal(message);
    }
}
