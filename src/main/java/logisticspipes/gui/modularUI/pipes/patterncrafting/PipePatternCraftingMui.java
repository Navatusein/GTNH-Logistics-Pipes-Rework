package logisticspipes.gui.modularUI.pipes.patterncrafting;

import static logisticspipes.gui.modularUI.pipes.patterncrafting.PatternEditor.LANG;
import static logisticspipes.gui.modularUI.pipes.patterncrafting.PatternEditor.SLOT;
import static logisticspipes.gui.modularUI.pipes.patterncrafting.PatternEditor.TEXT_COLOR;

import java.util.Locale;

import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.factory.GuiData;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.UISettings;
import com.cleanroommc.modularui.utils.item.IItemHandlerModifiable;
import com.cleanroommc.modularui.utils.item.InvWrapper;
import com.cleanroommc.modularui.value.sync.PanelSyncManager;
import com.cleanroommc.modularui.widget.ParentWidget;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.ScrollingTextWidget;
import com.cleanroommc.modularui.widgets.SlotGroupWidget;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;

import logisticspipes.compat.ModularUIHelper;
import logisticspipes.crafting.PatternCraftingHudState;
import logisticspipes.crafting.pattern.AbstractPattern;
import logisticspipes.crafting.pattern.PatternSource;
import logisticspipes.crafting.patternStack.PatternStackHelper;
import logisticspipes.gui.modularUI.LogisticsPipeMUI;
import logisticspipes.gui.modularUI.ModuleUpgradeSlots;
import logisticspipes.gui.modularUI.PipeSettingsPanel;
import logisticspipes.pipes.PipeItemsPatternCraftingLogistics;

/**
 * ModularUI GUI of the pattern crafting pipe, laid out like an ME interface with a pattern terminal under it.
 * <p>
 * The main window, top to bottom: the pattern slots, nine by four (click to select), the {@link PatternEditor} for the
 * selected pattern with its type tab, a status line and the player inventory. Left of it a column of buttons like AE
 * has: blocking mode, cancel and return; the crafting target is the working side in the pipe settings. Right of it the
 * upgrade slots of the pipe, like a chassis, with the pipe settings under them. NEI recipes can be transferred into the
 * selected pattern, see {@link PatternCraftingContainer}.
 */
public class PipePatternCraftingMui extends LogisticsPipeMUI {

    // the button column left of the main window, the upgrade column right of it
    private static final int LEFT = 22;
    private static final int MAIN_WIDTH = 176;
    // fits the 270 scaled pixels of a 1080p screen at the automatic GUI scale
    private static final int MAIN_HEIGHT = 264;
    private static final int WIDTH = LEFT + MAIN_WIDTH + ModuleUpgradeSlots.SIDE_WIDTH;
    private static final int HEIGHT = MAIN_HEIGHT;

    private static final int PATTERN_X = 7;
    private static final int PATTERN_Y = 17;
    private static final int PATTERN_COLUMNS = 9;
    private static final int EDITOR_X = (MAIN_WIDTH - PatternEditor.WIDTH) / 2;
    private static final int EDITOR_Y = 91;
    // the type tab outside the window, in the side column under the upgrades and the settings gear
    private static final int TYPE_TAB_X = LEFT + MAIN_WIDTH
            + ModuleUpgradeSlots.GAP
            + (ModuleUpgradeSlots.FRAME_WIDTH - PatternEditor.TAB_SIZE) / 2;
    private static final int TYPE_TAB_Y = EDITOR_Y + 21;
    private static final int STATUS_Y = 169;
    private static final int SIDE_BUTTON = 18;
    private static final int SIDE_BUTTON_X = 2;

    private static final String PATTERN_SLOT_GROUP = "pattern_crafting_patterns";

    private static final IDrawable LOCKED_SLOT = (context, x, y, width, height, widgetTheme) -> {
        GuiDraw.drawRect(x, y, width, height, 0xff8b8b8b);
        GuiDraw.drawRect(x + 1, y + 1, width - 2, height - 2, 0xff2b2b2b);
    };

    private final PipeItemsPatternCraftingLogistics patternPipe;

    private PatternEditorState state;
    private PatternCraftingSyncHandler actions;

    public PipePatternCraftingMui(PipeItemsPatternCraftingLogistics pipe) {
        super(pipe);
        this.patternPipe = pipe;
    }

    @Override
    public String getId() {
        return "pipe_pattern_crafting";
    }

    @Override
    public int getWidth() {
        return WIDTH;
    }

    @Override
    public int getHeight() {
        return HEIGHT;
    }

    @Override
    public ParentWidget addWidgets(ParentWidget widget, boolean addPlayerInventory) {
        // the panel is built in getPanel, it needs the sync manager and UI settings
        return widget;
    }

    @Override
    public ModularPanel getPanel(GuiData guiData, PanelSyncManager syncManager) {
        return getPanel(guiData, syncManager, null);
    }

    @Override
    public ModularPanel getPanel(GuiData guiData, PanelSyncManager syncManager, UISettings settings) {
        PatternSource source = PatternSource.of(patternPipe);
        // the client learns the selection from the server once the GUI opened
        int initialSlot = syncManager.isClient() ? 0 : PatternEditorState.findInitialSlot(source, 0);
        state = new PatternEditorState(source, initialSlot);
        actions = new PatternCraftingSyncHandler(state, patternPipe);
        syncManager.syncValue("pattern_crafting", actions);
        syncManager.registerSlotGroup(PATTERN_SLOT_GROUP, PATTERN_COLUMNS);
        if (settings != null && syncManager.isClient()) {
            // only the client needs the NEI hooks; the server keeps the default container (slot sync is identical)
            settings.customContainer(PatternCraftingContainer.supplier(actions));
        }

        ModularPanel panel = ModularPanel.defaultPanel(getId(), WIDTH, HEIGHT).background(IDrawable.EMPTY);
        ParentWidget<?> main = new ParentWidget<>().pos(LEFT, 0).size(MAIN_WIDTH, MAIN_HEIGHT)
                .background(ModularUIHelper.BACKGROUND_TEXTURE);
        panel.child(main);

        main.child(IKey.lang(LANG + "title").asWidget().pos(8, 6).color(TEXT_COLOR));
        addPatternSlots(main);
        PatternEditor editor = new PatternEditor(state, actions, EDITOR_X, EDITOR_Y).inputProgress(this::bufferedText)
                .outputProgress(this::requestedText);
        editor.addTo(panel, main);
        panel.child(editor.typeTab(TYPE_TAB_X, TYPE_TAB_Y));
        main.child(buildStatusLine());
        main.child(SlotGroupWidget.playerInventory(true));

        addSideButtons(panel);
        // the upgrades of the pipe, and its settings (sides, the working side is the crafting target) under them
        ModuleUpgradeSlots.addSide(
                panel,
                LEFT + MAIN_WIDTH + ModuleUpgradeSlots.GAP,
                4,
                ModuleUpgradeSlots
                        .pipeColumn(syncManager, "pattern_upgrades", patternPipe.getOriginalUpgradeManager(), () -> {
                            if (patternPipe.container != null) {
                                patternPipe.container.markDirty();
                            }
                        }),
                PipeSettingsPanel.button(panel, syncManager, "pattern_settings", patternPipe, null));
        return panel;
    }

    // region header and pattern slots

    private void addSideButtons(ModularPanel panel) {
        panel.child(buildBlockingModeButton().pos(SIDE_BUTTON_X, PATTERN_Y));
        panel.child(
                sideButton(PatternGuiIcons.CANCEL).pos(SIDE_BUTTON_X, EDITOR_Y).setEnabledIf(w -> state.hasPattern())
                        .onMousePressed(mouseButton -> {
                            if (mouseButton != 0) return false;
                            actions.cancelCraft();
                            return true;
                        }).tooltip(
                                tooltip -> tooltip.addLine(IKey.lang(LANG + "cancel"))
                                        .addLine(IKey.lang(LANG + "cancel.tip").style(EnumChatFormatting.GRAY))));
        panel.child(
                sideButton(PatternGuiIcons.RETURN).pos(SIDE_BUTTON_X, EDITOR_Y + SIDE_BUTTON + 2)
                        .onMousePressed(mouseButton -> {
                            if (mouseButton != 0) return false;
                            actions.returnInputs();
                            return true;
                        }).tooltip(
                                tooltip -> tooltip.addLine(IKey.lang(LANG + "return"))
                                        .addLine(IKey.lang(LANG + "return.tip").style(EnumChatFormatting.GRAY))));
    }

    private static ButtonWidget<?> sideButton(IDrawable icon) {
        return new ButtonWidget<>().size(SIDE_BUTTON, SIDE_BUTTON).overlay(icon);
    }

    private ButtonWidget<?> buildBlockingModeButton() {
        IDrawable icon = (context, x, y, width, height, widgetTheme) -> modeIcon()
                .draw(context, x, y, width, height, widgetTheme);
        return sideButton(icon).onMousePressed(mouseButton -> {
            if (mouseButton != 0) return false;
            actions.cycleBlockingMode();
            return true;
        }).tooltipAutoUpdate(true).tooltipBuilder(tooltip -> {
            tooltip.addLine(IKey.lang(LANG + "mode.title"));
            tooltip.addLine(IKey.lang(LANG + "mode." + modeKey()).style(EnumChatFormatting.WHITE));
            tooltip.addLine(IKey.lang(LANG + "mode." + modeKey() + ".tip").style(EnumChatFormatting.GRAY));
            if (actions.isBlockingModeFixed()) {
                tooltip.addLine(IKey.lang(LANG + "mode.fixed").style(EnumChatFormatting.YELLOW));
            }
        });
    }

    private IDrawable modeIcon() {
        return switch (actions.getBlockingMode()) {
            case OFF -> PatternGuiIcons.MODE_OFF;
            case BLOCKING -> PatternGuiIcons.MODE_BLOCKING;
            case SMART -> PatternGuiIcons.MODE_SMART;
        };
    }

    private String modeKey() {
        return actions.getBlockingMode().name().toLowerCase(Locale.ROOT);
    }

    private void addPatternSlots(ParentWidget<?> main) {
        IItemHandlerModifiable patterns = new InvWrapper(patternPipe.getPatternModule().getPatternInventory());
        int unlocked = patternPipe.getPatternModule().getUnlockedPatternSlots();
        for (int i = 0; i < PatternEditorState.PATTERN_SLOTS; i++) {
            int x = PATTERN_X + i % PATTERN_COLUMNS * SLOT;
            int y = PATTERN_Y + i / PATTERN_COLUMNS * SLOT;
            if (i >= unlocked) {
                // a row an upgrade unlocks, dark like the locked pattern rows of an ME interface
                main.child(new Widget<>().pos(x, y).size(SLOT, SLOT).background(LOCKED_SLOT));
                continue;
            }
            ModularSlot slot = new ModularSlot(patterns, i).slotGroup(PATTERN_SLOT_GROUP)
                    .filter(PatternEditorState::isPattern)
                    // ModularSlot does not forward onSlotChanged, so notify the module (HUD, interests, saving) here
                    .changeListener((stack, onlyAmountChanged, client, init) -> {
                        if (!client && !init) {
                            patternPipe.getPatternModule().markPatternInventoryDirty();
                        }
                    });
            main.child(
                    new PatternSelectSlot(i, state, actions).slot(slot).pos(x, y).tooltipBuilder(
                            tooltip -> tooltip.addLine(IKey.lang(LANG + "pattern.empty"))
                                    .addLine(IKey.lang(LANG + "pattern.empty.tip").style(EnumChatFormatting.GRAY))));
        }
    }

    // endregion

    // region pipe widgets around the editor

    // endregion

    // region status

    private IWidget buildStatusLine() {
        return new ScrollingTextWidget(IKey.dynamic(this::statusText)).pos(8, STATUS_Y).size(MAIN_WIDTH - 16, 10)
                .color(TEXT_COLOR).tooltipAutoUpdate(true).tooltipBuilder(tooltip -> {
                    tooltip.addLine(IKey.str(statusText()));
                    tooltip.addLine(
                            IKey.lang(LANG + "status.mode", StatCollector.translateToLocal(LANG + "mode." + modeKey()))
                                    .style(EnumChatFormatting.GRAY));
                });
    }

    private String statusText() {
        if (!state.hasPattern()) {
            return StatCollector.translateToLocal(LANG + "status.nopattern");
        }
        if (!state.getPattern().isConfigured()) {
            return StatCollector.translateToLocal(LANG + "status.unconfigured");
        }
        if (actions.isPatternUnsupported(state.getSelectedSlot())) {
            return EnumChatFormatting.RED + StatCollector.translateToLocal(LANG + "status.fluidupgrade");
        }
        PatternCraftingHudState.PatternInfo info = actions.getSelectedPatternInfo();
        if (info == null || info.getStatus().isEmpty()) {
            return StatCollector.translateToLocal(LANG + "status.idle");
        }
        return (info.isActive() ? EnumChatFormatting.DARK_GREEN + "● " + EnumChatFormatting.RESET : "")
                + info.getStatus();
    }

    // endregion

    // region progress texts

    private String bufferedText(int inputSlot) {
        PatternCraftingHudState.PatternInfo info = actions.getSelectedPatternInfo();
        if (info == null) {
            return null;
        }
        int buffered = 0;
        for (PatternCraftingHudState.IngredientInfo ingredient : info.getIngredients()) {
            if (ingredient.slot() == inputSlot) {
                buffered += ingredient.bufferedAmount();
            }
        }
        AbstractPattern pattern = state.getPattern();
        boolean fluid = PatternStackHelper.isFluid(pattern.getPatternStackInSlot(inputSlot));
        return buffered > 0 ? formatAmount(buffered, fluid) : null;
    }

    private String requestedText(int outputIndex) {
        PatternCraftingHudState.PatternInfo info = actions.getSelectedPatternInfo();
        if (info == null) {
            return null;
        }
        int requested = 0;
        for (PatternCraftingHudState.OutputInfo output : info.getOutputs()) {
            if (output.slot() == outputIndex) {
                requested += output.requestedAmount();
            }
        }
        AbstractPattern pattern = state.getPattern();
        boolean fluid = PatternStackHelper
                .isFluid(pattern.getPatternStackInSlot(pattern.getResultSlotStart() + outputIndex));
        return requested > 0 ? formatAmount(requested, fluid) : null;
    }

    private static String formatAmount(int amount, boolean fluid) {
        return fluid ? PatternGuiDraw.formatFluidAmount(amount) : PatternGuiDraw.formatCount(amount);
    }

    // endregion
}
