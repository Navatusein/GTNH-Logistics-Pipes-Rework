package logisticspipes.gui.modularUI.pipes.patterncrafting;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.IntFunction;

import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.oredict.OreDictionary;

import com.cleanroommc.modularui.api.IPanelHandler;
import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.IGuiAction;
import com.cleanroommc.modularui.api.widget.IWidget;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.drawable.GuiTextures;
import com.cleanroommc.modularui.drawable.ItemDrawable;
import com.cleanroommc.modularui.drawable.Rectangle;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.screen.RichTooltip;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.utils.item.IItemHandlerModifiable;
import com.cleanroommc.modularui.utils.item.InvWrapper;
import com.cleanroommc.modularui.value.StringValue;
import com.cleanroommc.modularui.widget.ParentWidget;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.ListWidget;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;

import logisticspipes.compat.ModularUIHelper;
import logisticspipes.crafting.PatternSatelliteInfo;
import logisticspipes.crafting.pattern.AbstractPattern;
import logisticspipes.crafting.pattern.DefaultPattern;
import logisticspipes.crafting.pattern.ProcessingPattern;
import logisticspipes.crafting.patternStack.IPatternStack;
import logisticspipes.crafting.patternStack.PatternFluidStack;
import logisticspipes.crafting.patternStack.PatternItemStack;
import logisticspipes.crafting.patternStack.PatternStackHelper;
import logisticspipes.gui.modularUI.AmountPopup;
import logisticspipes.gui.modularUI.pipes.patterncrafting.PatternEditorSyncHandler.PatternAction;

/**
 * Builds the editor for the pattern selected in a {@link PatternEditorState}, laid out like the AE pattern terminal:
 * the input entries (crafting or processing layout), a block of small buttons (clear, ignore NBT, x2, OreDict), the
 * arrow and the outputs in a column, plus satellite badges and selector. The pattern type is switched by a tab the host
 * GUI places beside the editor, see {@link #typeTab}.
 * <p>
 * Shared by the pattern crafting pipe GUI and the handheld pattern GUI. Positions are relative to the editor origin;
 * {@link #x(int)} and {@link #y(int)} turn them into positions in the parent the editor was added to.
 */
public class PatternEditor {

    public static final int WIDTH = 126;
    public static final int HEIGHT = 76;
    static final int SLOT = 18;
    public static final int TAB_SIZE = 22;
    public static final String SUBSTITUTIONS_BUTTON = "pattern_substitutions_button";

    private static final int PROCESSING_INPUT_X = 4;
    private static final int PROCESSING_INPUT_Y = 2;
    private static final int CRAFTING_INPUT_X = 13;
    private static final int CRAFTING_INPUT_Y = 11;
    private static final int OUTPUT_X = 106;
    private static final int PROCESSING_OUTPUT_Y = 2;
    private static final int CRAFTING_OUTPUT_Y = 11;
    // the small buttons, two by two, and the arrow under them, between the inputs and the outputs
    private static final int SMALL_BUTTONS_X = 79;
    private static final int SMALL_BUTTONS_Y = 11;
    private static final int SMALL_BUTTON = 12;
    private static final int SMALL_BUTTON_GAP = 1;
    private static final int ARROW_X = 82;
    private static final int ARROW_Y = 38;

    static final int TEXT_COLOR = 0x404040;
    static final String LANG = "gui.patterncrafting.";
    // "Accepts following" in an entry's tooltip: icons per row and in all
    private static final int ACCEPTS_PER_ROW = 10;
    private static final int ACCEPTS_SHOWN = 40;
    private static final int ACCEPTS_GAP = 2;
    private static final Map<String, List<ItemStack>> ORE_ITEMS = new HashMap<>();
    private static final ItemStack CRAFTING_ICON = new ItemStack(Blocks.crafting_table);
    private static final ItemStack PROCESSING_ICON = new ItemStack(Blocks.furnace);

    private final PatternEditorState state;
    private final PatternEditorSyncHandler actions;
    private final int originX;
    private final int originY;
    private IntFunction<String> inputProgress = inputSlot -> null;
    private IntFunction<String> outputProgress = outputIndex -> null;

    private IPanelHandler satelliteSelector;
    private IPanelHandler substitutionDialog;
    private AmountPopup amountPopup;
    private int substitutionSlot = -1;
    private int selectorInputSlot;
    private boolean selectorFluid;

    public PatternEditor(PatternEditorState state, PatternEditorSyncHandler actions, int originX, int originY) {
        this.state = state;
        this.actions = actions;
        this.originX = originX;
        this.originY = originY;
    }

    /**
     * Text drawn in blue in the top right corner of an input entry, e.g. how much of it is buffered.
     */
    public PatternEditor inputProgress(IntFunction<String> inputProgress) {
        this.inputProgress = inputProgress;
        return this;
    }

    /**
     * Text drawn in blue in the top right corner of an output entry, e.g. how much of it is requested.
     */
    public PatternEditor outputProgress(IntFunction<String> outputProgress) {
        this.outputProgress = outputProgress;
        return this;
    }

    public int x(int relativeX) {
        return originX + relativeX;
    }

    public int y(int relativeY) {
        return originY + relativeY;
    }

    public void addTo(ModularPanel panel) {
        addTo(panel, panel);
    }

    /**
     * @param panel  the panel of the GUI, the satellite selector opens over it
     * @param parent the widget the editor goes into, its origin is relative to that
     */
    public void addTo(ModularPanel panel, ParentWidget<?> parent) {
        satelliteSelector = IPanelHandler.simple(panel, this::buildSatelliteSelector, true);
        amountPopup = new AmountPopup(panel);
        substitutionDialog = IPanelHandler.simple(
                panel,
                (dialogParent, player) -> new PatternSubstitutionDialog(state, actions, substitutionSlot).build(),
                true);
        addWidgets(parent);
    }

    private void addWidgets(ParentWidget<?> panel) {
        panel.child(
                new Widget<>().pos(originX, originY).size(WIDTH, HEIGHT).background(new Rectangle().color(0x28000000)));
        panel.child(
                IKey.lang(LANG + "editor.nopattern").alignment(Alignment.Center).asWidget().pos(originX, originY)
                        .size(WIDTH, HEIGHT).color(0x606060).setEnabledIf(w -> !state.hasPattern()));

        IItemHandlerModifiable edited = new InvWrapper(state.getEditedInventory());
        BooleanSupplier crafting = () -> state.hasPattern() && !state.isProcessing();
        BooleanSupplier processing = () -> state.hasPattern() && state.isProcessing();
        for (int i = 0; i < DefaultPattern.INGREDIENT_SLOTS; i++) {
            addInputSlot(
                    panel,
                    edited,
                    i,
                    x(CRAFTING_INPUT_X + i % 3 * SLOT),
                    y(CRAFTING_INPUT_Y + i / 3 * SLOT),
                    crafting);
        }
        for (int i = 0; i < ProcessingPattern.INGREDIENT_SLOTS; i++) {
            addInputSlot(
                    panel,
                    edited,
                    i,
                    x(PROCESSING_INPUT_X + i % 4 * SLOT),
                    y(PROCESSING_INPUT_Y + i / 4 * SLOT),
                    processing);
        }
        for (int i = 0; i < DefaultPattern.RESULT_SLOTS; i++) {
            addOutputSlot(
                    panel,
                    edited,
                    DefaultPattern.INGREDIENT_SLOTS + i,
                    i,
                    x(OUTPUT_X),
                    y(CRAFTING_OUTPUT_Y + i * SLOT),
                    crafting);
        }
        for (int i = 0; i < ProcessingPattern.RESULT_SLOTS; i++) {
            addOutputSlot(
                    panel,
                    edited,
                    ProcessingPattern.INGREDIENT_SLOTS + i,
                    i,
                    x(OUTPUT_X),
                    y(PROCESSING_OUTPUT_Y + i * SLOT),
                    processing);
        }

        panel.child(
                new Widget<>().pos(x(ARROW_X), y(ARROW_Y)).size(20, 20)
                        .background(GuiTextures.PROGRESS_ARROW.getSubArea(0, 0, 1, 0.5f))
                        .setEnabledIf(w -> state.hasPattern()));
        addEditorButtons(panel);
    }

    private void addInputSlot(ParentWidget<?> panel, IItemHandlerModifiable edited, int inputSlot, int x, int y,
            BooleanSupplier visible) {
        ModularSlot slot = new ModularSlot(edited, inputSlot).ignoreMaxStackSize(true);
        panel.child(
                new PatternIngredientSlot().progressText(() -> inputProgress.apply(inputSlot))
                        .satelliteClick(() -> openSatelliteSelector(inputSlot))
                        .substitutionClick(() -> openSubstitutions(inputSlot)).middleClick(() -> openAmount(inputSlot))
                        .alternativeScroll(direction -> actions.cycleAlternative(inputSlot, direction))
                        .badgeDraw(() -> {
                            drawSatelliteBadge(inputSlot);
                            if (state.getPattern().getPatternStackInSlot(inputSlot) instanceof PatternItemStack item
                                    && item.hasSubstitution()) {
                                PatternSubstitutionDialog.drawSubstitutionMark(0, 0);
                            }
                        }).extraTooltip(tooltip -> addInputTooltip(tooltip, inputSlot))
                        .syncHandler(new PatternIngredientSlotSH(slot)).pos(x, y)
                        .setEnabledIf(w -> visible.getAsBoolean()));
    }

    private void addOutputSlot(ParentWidget<?> panel, IItemHandlerModifiable edited, int patternSlot, int outputIndex,
            int x, int y, BooleanSupplier visible) {
        ModularSlot slot = new ModularSlot(edited, patternSlot).ignoreMaxStackSize(true);
        panel.child(
                new PatternIngredientSlot().progressText(() -> outputProgress.apply(outputIndex))
                        .satelliteClick(() -> openSatelliteSelector(patternSlot))
                        .middleClick(() -> openAmount(patternSlot)).badgeDraw(() -> drawSatelliteBadge(patternSlot))
                        .mainOutput(
                                () -> actions.selectMainOutput(outputIndex),
                                () -> state.getPattern().getMainOutputSlot() == outputIndex)
                        .extraTooltip(tooltip -> {
                            tooltip.addLine(
                                    IKey.lang(
                                            LANG + (state.getPattern().getMainOutputSlot() == outputIndex
                                                    ? "output.main"
                                                    : "output.byproduct")));
                            addSatelliteTooltip(tooltip, patternSlot);
                            tooltip.spaceLine(ACCEPTS_GAP);
                            hint(tooltip, "hint.mmb", "hint.amount");
                            hint(tooltip, "hint.alt", "hint.mainoutput");
                            hint(tooltip, "hint.ctrl", "hint.byproduct");
                            hint(tooltip, "hint.shift", "hint.clear");
                        }).syncHandler(new PatternIngredientSlotSH(slot)).pos(x, y)
                        .setEnabledIf(w -> visible.getAsBoolean()));
    }

    private void addEditorButtons(ParentWidget<?> panel) {
        panel.child(
                smallButton(0, 0).overlay(smallIcon(PatternGuiIcons.CLEAR))
                        .onMousePressed(patternAction(PatternAction.CLEAR)).tooltip(
                                tooltip -> tooltip.addLine(IKey.lang(LANG + "clear"))
                                        .addLine(IKey.lang(LANG + "clear.tip").style(EnumChatFormatting.GRAY))));
        // like the AE pattern terminal: the ingot, or the ingot under a prohibition sign when nothing is substituted
        IDrawable substitutionIcon = (context, x, y, width, height,
                widgetTheme) -> smallIcon(
                        state.getPattern().hasIngredientSubstitutions() ? PatternGuiIcons.ORE_DICT_ON
                                : PatternGuiIcons.ORE_DICT_OFF).draw(context, x, y, width, height, widgetTheme);
        panel.child(
                smallButton(1, 0).name(SUBSTITUTIONS_BUTTON).overlay(substitutionIcon).onMousePressed(mouseButton -> {
                    if (mouseButton != 0) return false;
                    openSubstitutions(-1);
                    return true;
                }).tooltipAutoUpdate(true).tooltipBuilder(tooltip -> {
                    tooltip.addLine(IKey.lang(LANG + "oredict"));
                    tooltip.addLine(
                            IKey.lang(
                                    LANG + (state.getPattern().hasIngredientSubstitutions() ? "oredict.on"
                                            : "oredict.off"))
                                    .style(EnumChatFormatting.GRAY));
                    tooltip.addLine(IKey.lang(LANG + "oredict.click").style(EnumChatFormatting.DARK_GRAY));
                }));
        panel.child(
                smallButton(0, 1).overlay(IKey.str("x2").scale(0.6f))
                        .onMousePressed(patternAction(PatternAction.MULTIPLY)).tooltip(
                                tooltip -> tooltip.addLine(IKey.lang(LANG + "multiply"))
                                        .addLine(IKey.lang(LANG + "multiply.tip").style(EnumChatFormatting.GRAY))));
    }

    /**
     * The amount window of the request table for an entry: pieces for an item, mB for a fluid.
     */
    private void openAmount(int patternSlot) {
        if (!state.hasPattern()) {
            return;
        }
        IPatternStack stack = state.getPattern().getPatternStackInSlot(patternSlot);
        if (stack == null) {
            return;
        }
        if (stack instanceof PatternFluidStack fluid) {
            FluidStack fluidStack = fluid.makeFluidStack();
            amountPopup.open(
                    fluidStack.getLocalizedName(),
                    null,
                    fluidStack,
                    fluid.getAmount(),
                    amount -> actions.setAmount(patternSlot, amount));
        } else {
            ItemStack item = stack.makeDisplayItemStack();
            amountPopup.open(
                    item.getDisplayName(),
                    item,
                    null,
                    stack.getAmount(),
                    amount -> actions.setAmount(patternSlot, amount));
        }
    }

    private void openSubstitutions(int inputSlot) {
        if (!state.hasPattern()) {
            return;
        }
        substitutionSlot = inputSlot;
        substitutionDialog.deleteCachedPanel();
        substitutionDialog.openPanel();
    }

    private ButtonWidget<?> smallButton(int column, int row) {
        return editorButton(
                SMALL_BUTTONS_X + column * (SMALL_BUTTON + SMALL_BUTTON_GAP),
                SMALL_BUTTONS_Y + row * (SMALL_BUTTON + SMALL_BUTTON_GAP),
                SMALL_BUTTON,
                SMALL_BUTTON);
    }

    /**
     * The tab that switches the selected pattern between crafting and processing, like the side tab of the AE pattern
     * terminal: it shows a crafting table or a furnace.
     *
     * @param x position in the parent, not relative to the editor
     */
    public ButtonWidget<?> typeTab(int x, int y) {
        IDrawable icon = (context, drawX, drawY, width, height, widgetTheme) -> GuiDraw.drawItem(
                state.isProcessing() ? PROCESSING_ICON : CRAFTING_ICON,
                drawX + (width - 16) / 2,
                drawY + (height - 16) / 2,
                16,
                16,
                context.getCurrentDrawingZ());
        return new ButtonWidget<>().pos(x, y).size(TAB_SIZE, TAB_SIZE).background(ModularUIHelper.BACKGROUND_TEXTURE)
                .hoverBackground(ModularUIHelper.BACKGROUND_TEXTURE).overlay(icon)
                .onMousePressed(patternAction(PatternAction.TOGGLE_TYPE)).setEnabledIf(w -> state.hasPattern())
                .tooltipAutoUpdate(true).tooltipBuilder(tooltip -> {
                    tooltip.addLine(
                            IKey.lang(LANG + (state.isProcessing() ? "type.processing" : "type.crafting") + ".long"));
                    tooltip.addLine(IKey.lang(LANG + "type.tip").style(EnumChatFormatting.GRAY));
                });
    }

    /**
     * A button at an editor-relative position that is only shown while a pattern is selected.
     */
    ButtonWidget<?> editorButton(int relativeX, int relativeY, int width, int height) {
        return new ButtonWidget<>().pos(x(relativeX), y(relativeY)).size(width, height)
                .setEnabledIf(w -> state.hasPattern());
    }

    private IGuiAction.MousePressed patternAction(PatternAction action) {
        return mouseButton -> {
            if (mouseButton != 0) return false;
            actions.patternAction(action);
            return true;
        };
    }

    /**
     * An 8x8 icon in the middle of a small button.
     */
    private static IDrawable smallIcon(IDrawable icon) {
        return (context, x, y, width, height, widgetTheme) -> icon
                .draw(context, x + (width - 8) / 2, y + (height - 8) / 2, 8, 8, widgetTheme);
    }

    // region slot helpers

    private boolean hasEntry(int patternSlot) {
        return state.getPattern().getPatternStackInSlot(patternSlot) != null;
    }

    boolean isFluidEntry(int patternSlot) {
        return PatternStackHelper.isFluid(state.getPattern().getPatternStackInSlot(patternSlot));
    }

    private void addInputTooltip(RichTooltip tooltip, int inputSlot) {
        String buffered = inputProgress.apply(inputSlot);
        if (buffered != null) {
            tooltip.addLine(IKey.lang(LANG + "buffered", buffered).style(EnumChatFormatting.AQUA));
        }
        IPatternStack stack = state.getPattern().getPatternStackInSlot(inputSlot);
        PatternItemStack item = stack instanceof PatternItemStack itemStack ? itemStack : null;
        if (item != null && item.hasSubstitution()) {
            tooltip.addLine(IKey.str(PatternSubstitutionDialog.describe(item)).style(EnumChatFormatting.GOLD));
        }
        addSatelliteTooltip(tooltip, inputSlot);
        // the mouse, like the AE pattern terminal: the button in orange, what it does in grey
        List<IPatternStack> alternatives = state.getPattern().getAlternativesForInputSlot(inputSlot);
        tooltip.spaceLine(ACCEPTS_GAP);
        hint(tooltip, "hint.mmb", "hint.amount");
        if (!alternatives.isEmpty()) {
            hint(tooltip, "hint.shiftscroll", "hint.alternative");
        }
        if (item != null) {
            hint(tooltip, "hint.alt", "hint.substitutions");
        }
        hint(tooltip, "hint.ctrl", "hint.satellite");
        hint(tooltip, "hint.shift", "hint.clear");
        addAcceptsTooltip(tooltip, alternatives, item);
    }

    private static void hint(RichTooltip tooltip, String button, String action) {
        tooltip.addLine(
                IKey.str(
                        EnumChatFormatting.GOLD + StatCollector.translateToLocal(LANG + button)
                                + EnumChatFormatting.GRAY
                                + " - "
                                + StatCollector.translateToLocal(LANG + action)));
    }

    /**
     * Like AE, "Accepts following:" and the items the ingredient takes: the recipe's alternatives (shift + scroll picks
     * one), else every item of its ore dictionary name. As many rows as fit, then how many more there are.
     */
    private static void addAcceptsTooltip(RichTooltip tooltip, List<IPatternStack> alternatives,
            PatternItemStack item) {
        List<ItemStack> accepted = new ArrayList<>();
        if (!alternatives.isEmpty()) {
            for (IPatternStack alternative : alternatives) {
                accepted.add(alternative.makeDisplayItemStack());
            }
        } else if (item != null && item.getOreName() != null) {
            accepted = oreItems(item.getOreName());
        }
        if (accepted.size() < 2) {
            return;
        }
        tooltip.spaceLine(ACCEPTS_GAP);
        tooltip.addLine(IKey.lang(LANG + "alternatives").style(EnumChatFormatting.GRAY));
        int shown = accepted.size() > ACCEPTS_SHOWN ? ACCEPTS_SHOWN - 1 : accepted.size();
        for (int i = 0; i < shown; i++) {
            if (i > 0 && i % ACCEPTS_PER_ROW == 0) {
                tooltip.newLine();
            }
            tooltip.add(acceptedIcon(accepted.get(i)));
        }
        if (shown < accepted.size()) {
            tooltip.add(IKey.str(" +" + (accepted.size() - shown)).style(EnumChatFormatting.GRAY));
        }
        tooltip.newLine();
    }

    // an item with a gap around it, like the icons in AE's tooltip
    private static IDrawable acceptedIcon(ItemStack stack) {
        IDrawable item = new ItemDrawable(stack);
        IDrawable padded = (context, x, y, width, height, theme) -> item
                .draw(context, x + ACCEPTS_GAP / 2, y + ACCEPTS_GAP / 2, 16, 16, theme);
        return padded.asIcon().size(16 + ACCEPTS_GAP);
    }

    // the items of an ore name, wildcard entries as all their kinds; the ore dictionary doesn't change after loading
    private static List<ItemStack> oreItems(String oreName) {
        return ORE_ITEMS.computeIfAbsent(oreName, name -> {
            List<ItemStack> items = new ArrayList<>();
            for (ItemStack ore : OreDictionary.getOres(name)) {
                if (ore == null || ore.getItem() == null) {
                    continue;
                }
                if (ore.getItemDamage() != OreDictionary.WILDCARD_VALUE) {
                    items.add(ore);
                    continue;
                }
                List<ItemStack> kinds = new ArrayList<>();
                try {
                    ore.getItem().getSubItems(ore.getItem(), ore.getItem().getCreativeTab(), kinds);
                } catch (RuntimeException e) {
                    // some items list their kinds only with a world or a player; the plain one will do
                }
                if (kinds.isEmpty()) {
                    ItemStack plain = ore.copy();
                    plain.setItemDamage(0);
                    kinds.add(plain);
                }
                items.addAll(kinds);
            }
            return items;
        });
    }

    // endregion

    // region satellites

    private void drawSatelliteBadge(int inputSlot) {
        if (!hasEntry(inputSlot)) return;
        int x = 1, y = 1, width = 7, height = 7;
        boolean fluid = isFluidEntry(inputSlot);
        boolean assigned = isSatelliteAssigned(inputSlot, fluid);
        int fill = !assigned ? 0xff707070 : fluid ? 0xff00a8cc : 0xff2b6ee8;
        GuiDraw.drawRect(x, y, width, height, 0xff1a1a1a);
        GuiDraw.drawRect(x + 1, y + 1, width - 2, height - 2, fill);
        if (assigned) {
            GuiDraw.drawRect(x + 2, y + 2, width - 4, height - 4, 0xffffffff);
            GuiDraw.drawRect(x + 3, y + 3, width - 6, height - 6, fill);
        } else {
            GuiDraw.drawRect(x + 3, y + 2, 1, height - 4, 0xffffffff);
            GuiDraw.drawRect(x + 2, y + 3, width - 4, 1, 0xffffffff);
        }
    }

    private boolean isSatelliteAssigned(int inputSlot, boolean fluid) {
        return getSatelliteId(inputSlot, fluid) > 0 || !getSatelliteUuid(inputSlot, fluid).isEmpty();
    }

    private int getSatelliteId(int inputSlot, boolean fluid) {
        AbstractPattern pattern = state.getPattern();
        if (inputSlot >= pattern.getResultSlotStart()) {
            int outputSlot = inputSlot - pattern.getResultSlotStart();
            return fluid ? pattern.getFluidByproductSatelliteIdForOutputSlot(outputSlot)
                    : pattern.getByproductSatelliteIdForOutputSlot(outputSlot);
        }
        return fluid ? pattern.getFluidSatelliteIdForInputSlot(inputSlot)
                : pattern.getSatelliteIdForInputSlot(inputSlot);
    }

    private String getSatelliteUuid(int inputSlot, boolean fluid) {
        AbstractPattern pattern = state.getPattern();
        if (inputSlot >= pattern.getResultSlotStart()) {
            int outputSlot = inputSlot - pattern.getResultSlotStart();
            return fluid ? pattern.getFluidByproductSatelliteUuidForOutputSlot(outputSlot)
                    : pattern.getByproductSatelliteUuidForOutputSlot(outputSlot);
        }
        return fluid ? pattern.getFluidSatelliteUuidForInputSlot(inputSlot)
                : pattern.getSatelliteUuidForInputSlot(inputSlot);
    }

    private void addSatelliteTooltip(RichTooltip tooltip, int inputSlot) {
        boolean fluid = isFluidEntry(inputSlot);
        boolean output = inputSlot >= state.getPattern().getResultSlotStart();
        if (!isSatelliteAssigned(inputSlot, fluid)) {
            tooltip.addLine(IKey.lang(LANG + (output ? "byproduct.local" : "satellite.local")));
        } else {
            tooltip.addLine(
                    IKey.lang(
                            LANG + (output ? "byproduct.assigned" : "satellite.assigned"),
                            satelliteName(inputSlot, fluid)));
            PatternSatelliteInfo satellite = actions
                    .findSatellite(getSatelliteId(inputSlot, fluid), getSatelliteUuid(inputSlot, fluid), fluid);
            if (satellite != null) {
                tooltip.addLine(IKey.str(describeLocation(satellite)).style(EnumChatFormatting.GRAY));
            }
        }
        if (output) tooltip.addLine(IKey.lang(LANG + "byproduct.upgrade").style(EnumChatFormatting.GRAY));
    }

    private String satelliteName(int inputSlot, boolean fluid) {
        int id = getSatelliteId(inputSlot, fluid);
        PatternSatelliteInfo satellite = actions.findSatellite(id, getSatelliteUuid(inputSlot, fluid), fluid);
        return satellite != null ? satellite.displayName() : "#" + id;
    }

    private static String describeLocation(PatternSatelliteInfo satellite) {
        String distance = satellite.distance() >= 0 ? satellite.distance() + "m"
                : StatCollector.translateToLocal(LANG + "satellite.otherdim");
        return distance + ", D"
                + satellite.dimension()
                + " ("
                + satellite.x()
                + ", "
                + satellite.y()
                + ", "
                + satellite.z()
                + ")";
    }

    private void openSatelliteSelector(int inputSlot) {
        selectorInputSlot = inputSlot;
        selectorFluid = isFluidEntry(inputSlot);
        actions.refreshSatellites();
        satelliteSelector.deleteCachedPanel();
        satelliteSelector.openPanel();
    }

    private ModularPanel buildSatelliteSelector(ModularPanel parent, EntityPlayer player) {
        int inputSlot = selectorInputSlot;
        boolean fluid = selectorFluid;
        boolean output = inputSlot >= state.getPattern().getResultSlotStart();
        int displaySlot = output ? inputSlot - state.getPattern().getResultSlotStart() : inputSlot;
        ModularPanel panel = new ModularPanel("pattern_satellite_selector").size(184, 178)
                .background(ModularUIHelper.BACKGROUND_TEXTURE);
        panel.child(
                IKey.lang(
                        LANG + (output ? "byproduct.title." : "satellite.title.") + (fluid ? "fluid" : "item"),
                        displaySlot + 1).asWidget().pos(8, 7).color(TEXT_COLOR));
        panel.child(ButtonWidget.panelCloseButton());
        StringValue search = new StringValue("");
        panel.child(
                new TextFieldWidget().value(search).pos(8, 20).size(168, 14)
                        .hintText(StatCollector.translateToLocal(LANG + "satellite.search")));
        ListWidget<IWidget, ?> list = new ListWidget<>();
        list.pos(8, 38).size(168, 132);
        int[] builtRevision = { actions.getSatelliteRevision() };
        fillSatelliteRows(panel, list, search, inputSlot, fluid);
        list.onUpdateListener(w -> {
            if (builtRevision[0] != actions.getSatelliteRevision()) {
                builtRevision[0] = actions.getSatelliteRevision();
                w.removeAll();
                fillSatelliteRows(panel, w, search, inputSlot, fluid);
            }
        });
        panel.child(list);
        return panel;
    }

    private void fillSatelliteRows(ModularPanel panel, ListWidget<IWidget, ?> list, StringValue search, int inputSlot,
            boolean fluid) {
        int currentId = getSatelliteId(inputSlot, fluid);
        String currentUuid = getSatelliteUuid(inputSlot, fluid);
        list.addChild(
                satelliteRow(
                        panel,
                        search,
                        StatCollector.translateToLocal(
                                LANG + (inputSlot >= state.getPattern().getResultSlotStart() ? "byproduct.local.row"
                                        : "satellite.local.row")),
                        "local none",
                        currentId <= 0 && currentUuid.isEmpty(),
                        inputSlot,
                        0,
                        "",
                        fluid),
                -1);
        PatternSatelliteInfo.SatelliteType type = fluid ? PatternSatelliteInfo.SatelliteType.FLUID
                : PatternSatelliteInfo.SatelliteType.ITEM;
        for (PatternSatelliteInfo satellite : actions.getSatellites()) {
            if (satellite.type() != type) {
                continue;
            }
            boolean current = !currentUuid.isEmpty() ? currentUuid.equals(satellite.uuid())
                    : satellite.id() == currentId;
            String label = (satellite.favorite() ? "★ " : "") + satellite.displayName()
                    + EnumChatFormatting.GRAY
                    + "  "
                    + describeLocation(satellite);
            list.addChild(
                    satelliteRow(
                            panel,
                            search,
                            label,
                            satellite.getSearchText(),
                            current,
                            inputSlot,
                            satellite.id(),
                            satellite.uuid(),
                            fluid),
                    -1);
        }
    }

    private IWidget satelliteRow(ModularPanel panel, StringValue search, String label, String searchText,
            boolean current, int inputSlot, int satelliteId, String satelliteUuid, boolean fluid) {
        String text = (current ? EnumChatFormatting.YELLOW + "» " + EnumChatFormatting.RESET : "") + label;
        return new ButtonWidget<>().width(162).height(14)
                .overlay(IKey.str(text).alignment(Alignment.CenterLeft).scale(0.8f))
                .setEnabledIf(w -> matchesSearch(searchText, search.getStringValue())).onMousePressed(mouseButton -> {
                    if (mouseButton != 0) return false;
                    actions.assignSatellite(inputSlot, satelliteId, satelliteUuid, fluid);
                    panel.closeIfOpen();
                    return true;
                });
    }

    private static boolean matchesSearch(String searchText, String query) {
        if (query == null || query.trim().isEmpty()) {
            return true;
        }
        String haystack = searchText.toLowerCase(Locale.ROOT);
        for (String token : query.toLowerCase(Locale.ROOT).trim().split("\\s+")) {
            if (!haystack.contains(token)) {
                return false;
            }
        }
        return true;
    }

    // endregion
}
