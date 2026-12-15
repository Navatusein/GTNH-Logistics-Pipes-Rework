package logisticspipes.gui.modularUI.pipes.patterncrafting;

import static logisticspipes.gui.modularUI.pipes.patterncrafting.PatternEditor.LANG;
import static logisticspipes.gui.modularUI.pipes.patterncrafting.PatternEditor.SLOT;
import static logisticspipes.gui.modularUI.pipes.patterncrafting.PatternEditor.TEXT_COLOR;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.oredict.OreDictionary;

import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.drawable.GuiTextures;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widgets.ButtonWidget;

import logisticspipes.compat.ModularUIHelper;
import logisticspipes.crafting.pattern.AbstractPattern;
import logisticspipes.crafting.patternStack.PatternItemStack;
import logisticspipes.utils.item.DictItemIdentifier;

/**
 * Chooses per item ingredient of the edited pattern what it may be substituted by, laid out like the "Select OreDict
 * Type" window of the request table Mk2: the ingredients of the pattern at the top, the choice for the picked one under
 * them. An ingredient takes only itself, or any item with one of its ore dictionary names, and optionally the same item
 * with any NBT. Every change goes to the server right away.
 */
final class PatternSubstitutionDialog {

    static final String PANEL_NAME = "pattern_substitutions";

    private static final int WIDTH = 176;
    private static final int GRID_Y = 18;
    private static final int PREVIEW_ITEMS = 8;
    private static final int SELECTED_COLOR = 0xff55aaff;
    private static final int MARK_COLOR = 0xffe89628;

    private final PatternEditorState state;
    private final PatternEditorSyncHandler actions;
    private int selectedSlot;

    PatternSubstitutionDialog(PatternEditorState state, PatternEditorSyncHandler actions, int selectedSlot) {
        this.state = state;
        this.actions = actions;
        this.selectedSlot = selectedSlot >= 0 ? selectedSlot : firstItemIngredient();
    }

    ModularPanel build() {
        int columns = state.isProcessing() ? 4 : 3;
        int ingredients = state.hasPattern() ? state.getPattern().getIngredientSlotCount() : 0;
        int rows = Math.max(1, (ingredients + columns - 1) / columns);
        int gridX = (WIDTH - columns * SLOT) / 2;
        int choiceY = GRID_Y + rows * SLOT + 6;
        int previewY = choiceY + 18;
        int nbtY = previewY + 22;
        int height = nbtY + 22;

        ModularPanel panel = new ModularPanel(PANEL_NAME).size(WIDTH, height)
                .background(ModularUIHelper.BACKGROUND_TEXTURE);
        panel.child(IKey.lang(LANG + "substitution.title").asWidget().pos(8, 6).color(TEXT_COLOR));
        panel.child(ButtonWidget.panelCloseButton());

        for (int slot = 0; slot < ingredients; slot++) {
            int inputSlot = slot;
            panel.child(
                    new ButtonWidget<>().pos(gridX + slot % columns * SLOT, GRID_Y + slot / columns * SLOT)
                            .size(SLOT, SLOT).background(GuiTextures.SLOT_ITEM).hoverBackground(GuiTextures.SLOT_ITEM)
                            .overlay(ingredientIcon(inputSlot)).onMousePressed(mouseButton -> {
                                if (mouseButton != 0 || ingredient(inputSlot) == null) return false;
                                selectedSlot = inputSlot;
                                return true;
                            }).tooltipAutoUpdate(true).tooltipBuilder(tooltip -> {
                                PatternItemStack item = ingredient(inputSlot);
                                if (item != null) {
                                    tooltip.addLine(IKey.str(item.makeDisplayItemStack().getDisplayName()));
                                    tooltip.addLine(IKey.str(describe(item)).style(EnumChatFormatting.GRAY));
                                }
                            }));
        }

        panel.child(
                IKey.lang(LANG + "substitution.select").alignment(Alignment.Center).asWidget().pos(8, choiceY)
                        .size(WIDTH - 16, 14).color(0x606060).setEnabledIf(w -> selected() == null));
        panel.child(
                new ButtonWidget<>().pos(8, choiceY).size(14, 14).overlay(IKey.str("<"))
                        .onMousePressed(mouseButton -> step(mouseButton, -1)).setEnabledIf(w -> canChoose()));
        panel.child(
                IKey.dynamic(this::choiceText).alignment(Alignment.Center).asWidget().pos(24, choiceY + 3)
                        .size(WIDTH - 48, 10).color(TEXT_COLOR).setEnabledIf(w -> selected() != null));
        panel.child(
                new ButtonWidget<>().pos(WIDTH - 22, choiceY).size(14, 14).overlay(IKey.str(">"))
                        .onMousePressed(mouseButton -> step(mouseButton, 1)).setEnabledIf(w -> canChoose()));
        panel.child(
                new Widget<>().pos((WIDTH - PREVIEW_ITEMS * SLOT) / 2, previewY).size(PREVIEW_ITEMS * SLOT, SLOT)
                        .background(preview()).setEnabledIf(w -> selected() != null));
        panel.child(
                new ButtonWidget<>().pos(8, nbtY).size(WIDTH - 16, 14).overlay(IKey.dynamic(this::nbtText))
                        .onMousePressed(mouseButton -> {
                            PatternItemStack item = selected();
                            if (mouseButton != 0 || item == null) return false;
                            actions.setSubstitution(selectedSlot, item.getOreName(), !item.isIgnoreNbt());
                            return true;
                        }).setEnabledIf(w -> selected() != null)
                        .tooltip(tooltip -> tooltip.addLine(IKey.lang(LANG + "substitution.nbt.tip"))));
        return panel;
    }

    // region choice

    private PatternItemStack ingredient(int inputSlot) {
        if (!state.hasPattern()) {
            return null;
        }
        AbstractPattern pattern = state.getPattern();
        if (inputSlot < 0 || inputSlot >= pattern.getIngredientSlotCount()) {
            return null;
        }
        return pattern.getPatternStackInSlot(inputSlot) instanceof PatternItemStack item ? item : null;
    }

    private PatternItemStack selected() {
        return ingredient(selectedSlot);
    }

    private int firstItemIngredient() {
        if (!state.hasPattern()) {
            return -1;
        }
        for (int slot = 0; slot < state.getPattern().getIngredientSlotCount(); slot++) {
            if (ingredient(slot) != null) {
                return slot;
            }
        }
        return -1;
    }

    /**
     * @return what the ingredient may be: null for only itself, then each of its ore dictionary names
     */
    private static List<String> choices(PatternItemStack item) {
        List<String> choices = new ArrayList<>();
        choices.add(null);
        DictItemIdentifier dict = item.getItemIdentifierStack().getItem().getDictIdentifiers();
        if (dict != null) {
            choices.addAll(dict.getNames());
        }
        return choices;
    }

    private boolean canChoose() {
        PatternItemStack item = selected();
        return item != null && choices(item).size() > 1;
    }

    private boolean step(int mouseButton, int direction) {
        PatternItemStack item = selected();
        if (mouseButton != 0 || item == null) {
            return false;
        }
        List<String> choices = choices(item);
        int index = Math.max(0, choices.indexOf(item.getOreName()));
        String next = choices.get((index + direction + choices.size()) % choices.size());
        actions.setSubstitution(selectedSlot, next, item.isIgnoreNbt());
        return true;
    }

    private String choiceText() {
        PatternItemStack item = selected();
        if (item == null) {
            return "";
        }
        return item.getOreName() == null ? StatCollector.translateToLocal(LANG + "substitution.exact")
                : StatCollector.translateToLocalFormatted(LANG + "substitution.ore", item.getOreName());
    }

    private String nbtText() {
        PatternItemStack item = selected();
        boolean on = item != null && item.isIgnoreNbt();
        return StatCollector.translateToLocalFormatted(
                LANG + "substitution.nbt",
                StatCollector.translateToLocal(LANG + (on ? "enabled" : "disabled")));
    }

    static String describe(PatternItemStack item) {
        String text = item.getOreName() == null ? StatCollector.translateToLocal(LANG + "substitution.exact")
                : StatCollector.translateToLocalFormatted(LANG + "substitution.ore", item.getOreName());
        if (item.isIgnoreNbt()) {
            text += ", " + StatCollector.translateToLocal(LANG + "substitution.anynbt");
        }
        return text;
    }

    // endregion

    // region drawing

    private IDrawable ingredientIcon(int inputSlot) {
        return (context, x, y, width, height, widgetTheme) -> {
            PatternItemStack item = ingredient(inputSlot);
            if (item == null) {
                return;
            }
            GuiDraw.drawItem(item.makeDisplayItemStack(), x + 1, y + 1, 16, 16, context.getCurrentDrawingZ());
            if (item.hasSubstitution()) {
                drawSubstitutionMark(x, y);
            }
            if (inputSlot == selectedSlot) {
                GuiDraw.drawBorderInsideXYWH(x, y, width, height, 1, SELECTED_COLOR);
            }
        };
    }

    /**
     * The mark of an ingredient that may be substituted, in the bottom left corner of its slot.
     */
    static void drawSubstitutionMark(int x, int y) {
        GuiDraw.drawRect(x + 1, y + 13, 4, 4, 0xff1a1a1a);
        GuiDraw.drawRect(x + 1, y + 13, 3, 3, MARK_COLOR);
    }

    // the items the chosen substitution takes, as many as fit
    private IDrawable preview() {
        return (context, x, y, width, height, widgetTheme) -> {
            PatternItemStack item = selected();
            if (item == null) {
                return;
            }
            List<ItemStack> items = item.getOreName() == null ? Collections.singletonList(item.makeDisplayItemStack())
                    : OreDictionary.getOres(item.getOreName());
            int shown = Math.min(PREVIEW_ITEMS, items.size());
            int left = x + (width - shown * SLOT) / 2;
            for (int i = 0; i < shown; i++) {
                ItemStack stack = items.get(i).copy();
                if (stack.getItemDamage() == OreDictionary.WILDCARD_VALUE) {
                    stack.setItemDamage(0);
                }
                stack.stackSize = 1;
                GuiTextures.SLOT_ITEM.draw(context, left + i * SLOT, y, SLOT, SLOT, widgetTheme);
                GuiDraw.drawItem(stack, left + i * SLOT + 1, y + 1, 16, 16, context.getCurrentDrawingZ());
            }
        };
    }

    // endregion
}
