package logisticspipes.gui.modularUI;

import java.util.function.IntConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.FontRenderer;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.util.EnumChatFormatting;
import net.minecraft.util.StatCollector;
import net.minecraftforge.fluids.FluidStack;

import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;

import com.cleanroommc.modularui.api.IPanelHandler;
import com.cleanroommc.modularui.api.UpOrDown;
import com.cleanroommc.modularui.api.drawable.IDrawable;
import com.cleanroommc.modularui.api.drawable.IKey;
import com.cleanroommc.modularui.api.widget.Interactable;
import com.cleanroommc.modularui.drawable.GuiDraw;
import com.cleanroommc.modularui.drawable.GuiTextures;
import com.cleanroommc.modularui.screen.ModularPanel;
import com.cleanroommc.modularui.utils.Alignment;
import com.cleanroommc.modularui.value.IntValue;
import com.cleanroommc.modularui.widget.ParentWidget;
import com.cleanroommc.modularui.widget.Widget;
import com.cleanroommc.modularui.widget.sizer.Unit;
import com.cleanroommc.modularui.widgets.ButtonWidget;
import com.cleanroommc.modularui.widgets.textfield.TextFieldWidget;

import logisticspipes.compat.ModularUIHelper;
import logisticspipes.config.Configs;

/**
 * A small window that asks for an amount: a number field, buttons that add to and take from it and a confirm button.
 * The request table uses it for requests and the pattern editor for the amount of an entry.
 */
public class AmountPopup {

    // wide enough for the field to show a full amount: fluids are counted in mB and run into many digits
    private static final int WIDTH = 184;
    // the four step buttons, and the fields for their values, share the width of the window
    private static final int STEP_WIDTH = 40;
    private static final int STEP_SPACING = 42;
    private static final int HEIGHT = 80;
    // the face with the values of the buttons and of the mouse wheel is taller
    private static final int STEPS_HEIGHT = 104;
    private static final int TEXT_COLOR = 0x404040;
    private static final int MAX_AMOUNT = 999_999_999;
    private static final int CRAFT_MARK_COLOR = 0xffffff;

    private final IPanelHandler panelHandler;

    private String title = "";
    private ItemStack iconItem;
    private FluidStack iconFluid;
    private int amount = 1;
    // what the "All" button sets, 0 for a window without that button
    private int allAmount;
    // true when the amount is crafted, not taken from what the network has
    private boolean craft;
    private IntConsumer onConfirm = value -> {};

    // true while the window shows the values of its buttons for editing instead of the amount
    private boolean editingSteps;
    private final int[] editedSteps = new int[4];
    private final int[] editedScrollSteps = new int[4];

    public AmountPopup(ModularPanel parent) {
        panelHandler = IPanelHandler.simple(parent, this::build, true);
    }

    /**
     * Opens the window.
     *
     * @param title     the translated headline
     * @param iconItem  the item the amount is for, or null
     * @param iconFluid the fluid the amount is for, or null
     * @param amount    the amount to start with
     * @param onConfirm gets the chosen amount
     */
    public void open(String title, ItemStack iconItem, FluidStack iconFluid, int amount, IntConsumer onConfirm) {
        open(title, iconItem, iconFluid, amount, 0, onConfirm);
    }

    /**
     * @param allAmount all there is of what the amount is for: a button sets the amount to it. 0 for no such button.
     */
    public void open(String title, ItemStack iconItem, FluidStack iconFluid, int amount, int allAmount,
            IntConsumer onConfirm) {
        open(title, iconItem, iconFluid, amount, allAmount, false, onConfirm);
    }

    /**
     * @param craft true when the amount is crafted: the window marks the icon and its button says so
     */
    public void open(String title, ItemStack iconItem, FluidStack iconFluid, int amount, int allAmount, boolean craft,
            IntConsumer onConfirm) {
        this.craft = craft;
        this.allAmount = Math.max(0, allAmount);
        this.editingSteps = false;
        this.title = title;
        this.iconItem = iconItem;
        this.iconFluid = iconFluid;
        this.amount = clamp(amount);
        this.onConfirm = onConfirm;
        // the window reads its content while it is drawn, so an open one just shows the new request
        if (!panelHandler.isPanelOpen()) {
            // with and without the "All" button the window is laid out differently
            panelHandler.deleteCachedPanel();
            panelHandler.openPanel();
        }
    }

    private static int clamp(long value) {
        return (int) Math.max(1, Math.min(MAX_AMOUNT, value));
    }

    private ModularPanel build(ModularPanel parent, EntityPlayer player) {
        AmountField field = new AmountField();
        ModularPanel panel = new ModularPanel("amount_popup") {

            /**
             * The wheel changes the amount by its own values: the first one, the second with shift, the third with ctrl
             * and the fourth with both.
             */
            @Override
            public boolean onMouseScroll(UpOrDown scrollDirection, int scrolled) {
                if (editingSteps) {
                    return super.onMouseScroll(scrollDirection, scrolled);
                }
                int index = (Interactable.hasControlDown() ? 2 : 0) + (Interactable.hasShiftDown() ? 1 : 0);
                boolean typing = field.isFocused();
                commitField(this);
                addStep(scrollDirection.modifier * Configs.AMOUNT_POPUP_SCROLL_STEPS[index]);
                if (typing) {
                    // the player can go on typing over the new number
                    getContext().focus(field);
                    field.selectAmount(amount);
                }
                return true;
            }
        }.width(WIDTH).height(() -> editingSteps ? STEPS_HEIGHT : HEIGHT, Unit.Measure.PIXEL)
                .background(ModularUIHelper.BACKGROUND_TEXTURE);
        panel.child(
                IKey.dynamic(() -> editingSteps ? StatCollector.translateToLocal("gui.amountpopup.steps") : title)
                        .asWidget().pos(8, 7).width(WIDTH - 28).color(TEXT_COLOR));
        panel.child(ButtonWidget.panelCloseButton());

        // the window has two faces: the amount, and the values of its buttons
        ParentWidget<?> amountPage = new ParentWidget<>().pos(0, 0).size(WIDTH, HEIGHT)
                .setEnabledIf(w -> !editingSteps);
        ParentWidget<?> stepsPage = new ParentWidget<>().pos(0, 0).size(WIDTH, STEPS_HEIGHT)
                .setEnabledIf(w -> editingSteps);
        panel.child(amountPage);
        panel.child(stepsPage);

        IDrawable icon = (context, x, y, width, height, widgetTheme) -> {
            GuiTextures.SLOT_ITEM.draw(context, x, y, width, height, widgetTheme);
            if (iconFluid != null) {
                GuiDraw.drawFluidTexture(iconFluid, x + 1, y + 1, 16, 16, context.getCurrentDrawingZ());
            } else if (iconItem != null) {
                GuiDraw.drawItem(iconItem, x + 1, y + 1, 16, 16, context.getCurrentDrawingZ());
            }
            if (craft) {
                GL11.glPushAttrib(GL11.GL_ENABLE_BIT);
                GL11.glDisable(GL11.GL_LIGHTING);
                GL11.glDisable(GL11.GL_DEPTH_TEST);
                drawCraftMark(x, y);
                GL11.glPopAttrib();
            }
        };
        amountPage.child(new Widget<>().pos(8, 20).size(18, 18).overlay(icon));

        amountPage.child(
                field.pos(30, 22).size(allAmount > 0 ? 76 : 104, 14).setNumbers(1, MAX_AMOUNT)
                        .value(new IntValue.Dynamic(() -> amount, value -> amount = clamp(value))));
        if (allAmount > 0) {
            amountPage.child(
                    new ButtonWidget<>().pos(109, 21).size(26, 16).overlay(IKey.lang("gui.amountpopup.all").scale(0.8f))
                            .onMousePressed(mouseButton -> {
                                if (mouseButton != 0) return false;
                                commitField(panel);
                                amount = clamp(allAmount);
                                Interactable.playButtonClickSound();
                                return true;
                            }).tooltipAutoUpdate(true).tooltipBuilder(
                                    tooltip -> tooltip
                                            .addLine(IKey.lang("gui.amountpopup.all.tip", String.valueOf(allAmount)))));
        }
        amountPage.child(
                new ButtonWidget<>().pos(WIDTH - 8 - 38, 21).size(38, 16).overlay(
                        IKey.dynamic(
                                () -> StatCollector
                                        .translateToLocal(craft ? "gui.amountpopup.craft" : "gui.amountpopup.ok")))
                        .onMousePressed(mouseButton -> {
                            if (mouseButton != 0) return false;
                            Interactable.playButtonClickSound();
                            commitField(panel);
                            int chosen = amount;
                            panelHandler.closePanel();
                            onConfirm.accept(chosen);
                            return true;
                        }));

        for (int i = 0; i < 4; i++) {
            int x = 8 + i * STEP_SPACING;
            amountPage.child(stepButton(panel, i, 1).pos(x, 42));
            amountPage.child(stepButton(panel, i, -1).pos(x, 58));
        }

        // the values of the buttons and of the mouse wheel: what they are for, a row of fields for each and a button
        // to keep them
        stepsPage.child(
                IKey.lang("gui.amountpopup.steps.buttons").asWidget().pos(8, 19).width(WIDTH - 16)
                        .alignment(Alignment.TopLeft).color(TEXT_COLOR));
        stepsPage.child(
                IKey.lang("gui.amountpopup.steps.wheel").asWidget().pos(8, 47).width(WIDTH - 16)
                        .alignment(Alignment.TopLeft).color(TEXT_COLOR));
        String[] modifiers = { "none", "shift", "ctrl", "both" };
        for (int i = 0; i < 4; i++) {
            int x = 8 + i * STEP_SPACING;
            stepsPage.child(stepField(editedSteps, i).pos(x, 29));
            stepsPage.child(stepField(editedScrollSteps, i).pos(x, 57));
            stepsPage.child(
                    IKey.lang("gui.amountpopup.steps.wheel." + modifiers[i]).scale(0.6f).asWidget().pos(x, 73)
                            .size(STEP_WIDTH, 6).alignment(Alignment.Center).color(TEXT_COLOR));
        }
        stepsPage.child(
                new ButtonWidget<>().pos(WIDTH - 8 - 44, 83).size(44, 14).overlay(IKey.lang("gui.amountpopup.done"))
                        .onMousePressed(mouseButton -> {
                            if (mouseButton != 0) return false;
                            Interactable.playButtonClickSound();
                            commitField(panel);
                            Configs.setAmountPopupSteps(editedSteps);
                            Configs.saveAmountPopupSteps();
                            Configs.setAmountPopupScrollSteps(editedScrollSteps);
                            Configs.saveAmountPopupScrollSteps();
                            editingSteps = false;
                            panel.scheduleResize();
                            return true;
                        }));

        // left of the window: switches between the two faces, going back this way keeps the old values
        IDrawable gear = (context, x, y, width, height, widgetTheme) -> {
            GuiTextures.GEAR.draw(context, x + (width - 12) / 2, y + (height - 12) / 2, 12, 12, widgetTheme);
            if (editingSteps) {
                GuiDraw.drawBorderInsideXYWH(x, y, width, height, 1, 0xffffffff);
            }
        };
        panel.child(new ButtonWidget<>().pos(-20, 4).size(18, 18).overlay(gear).onMousePressed(mouseButton -> {
            if (mouseButton != 0) return false;
            Interactable.playButtonClickSound();
            commitField(panel);
            if (!editingSteps) {
                System.arraycopy(Configs.AMOUNT_POPUP_STEPS, 0, editedSteps, 0, editedSteps.length);
                System.arraycopy(Configs.AMOUNT_POPUP_SCROLL_STEPS, 0, editedScrollSteps, 0, editedScrollSteps.length);
            }
            editingSteps = !editingSteps;
            panel.scheduleResize();
            return true;
        }).tooltipBuilder(tooltip -> {
            tooltip.addLine(IKey.lang("gui.amountpopup.steps"));
            tooltip.addLine(IKey.lang("gui.amountpopup.steps.tip").style(EnumChatFormatting.GRAY));
        }));
        return panel;
    }

    /**
     * What is typed into a field only becomes its value when the field loses the keyboard. A button that works with the
     * amount takes the keyboard away first, otherwise the field would overwrite what the button did.
     */
    private static void commitField(ModularPanel panel) {
        if (panel.isValid()) {
            panel.getContext().removeFocus();
        }
    }

    /**
     * Takes the keyboard as soon as the window is open, with its number selected: typing replaces it right away.
     */
    private static class AmountField extends TextFieldWidget {

        // how long after the window opened the field still makes sure that it has the keyboard and its number
        // selected: the click that opened the window can take the focus away again
        private static final int SELECT_TICKS = 10;

        private int ticks;
        private String initialText;

        @Override
        public void onUpdate() {
            // puts the number into the field while it has no focus
            super.onUpdate();
            if (ticks >= SELECT_TICKS || !isValid()) {
                return;
            }
            if (initialText == null) {
                initialText = getText();
            }
            if (!initialText.equals(getText())) {
                // the player is typing already
                ticks = SELECT_TICKS;
                return;
            }
            if (Mouse.isButtonDown(0) || Mouse.isButtonDown(1) || Mouse.isButtonDown(2)) {
                // still the click that opened the window, or the player places the cursor
                if (ticks > 0) {
                    ticks = SELECT_TICKS;
                }
                return;
            }
            ticks++;
            if (!isFocused()) {
                getContext().focus(this);
            }
            if (!handler.hasTextMarked()) {
                handler.markAll();
            }
        }

        /**
         * Shows the amount while the field has the keyboard, selected so that typing replaces it.
         */
        void selectAmount(int amount) {
            setText(String.valueOf(amount));
            handler.markAll();
        }
    }

    /**
     * @param index which of the four button values the button works with
     * @param sign  1 to add it, -1 to take it away
     */
    private ButtonWidget<?> stepButton(ModularPanel panel, int index, int sign) {
        return new ButtonWidget<>().size(STEP_WIDTH, 14)
                .overlay(IKey.dynamic(() -> (sign > 0 ? "+" : "-") + Configs.AMOUNT_POPUP_STEPS[index]).scale(0.8f))
                .onMousePressed(mouseButton -> {
                    if (mouseButton != 0) return false;
                    commitField(panel);
                    addStep(sign * Configs.AMOUNT_POPUP_STEPS[index]);
                    Interactable.playButtonClickSound();
                    return true;
                });
    }

    private static TextFieldWidget stepField(int[] values, int index) {
        return new TextFieldWidget().size(STEP_WIDTH, 14).setNumbers(1, Configs.MAX_AMOUNT_POPUP_STEP).value(
                new IntValue.Dynamic(
                        () -> values[index],
                        value -> values[index] = Math.max(1, Math.min(Configs.MAX_AMOUNT_POPUP_STEP, value))));
    }

    private void addStep(int step) {
        // from the starting 1 a bigger step goes to the round number: 1000 instead of 1001
        amount = amount == 1 && step > 1 ? step : clamp((long) amount + step);
    }

    // the mark the request table puts on what it crafts, in the bottom right corner of the slot
    private static void drawCraftMark(int slotX, int slotY) {
        FontRenderer font = Minecraft.getMinecraft().fontRenderer;
        String text = StatCollector.translateToLocal("gui.amountpopup.craft.mark");
        float scale = 0.5f;
        GL11.glPushMatrix();
        GL11.glTranslatef(slotX + 17 - font.getStringWidth(text) * scale, slotY + 17 - font.FONT_HEIGHT * scale, 0);
        GL11.glScalef(scale, scale, 1);
        font.drawStringWithShadow(text, 0, 0, CRAFT_MARK_COLOR);
        GL11.glPopMatrix();
        GL11.glColor4f(1, 1, 1, 1);
    }
}
