package logisticspipes.gui.modularUI.pipes.patterncrafting;

import net.minecraft.item.ItemStack;

import com.cleanroommc.modularui.utils.MouseData;
import com.cleanroommc.modularui.value.sync.PhantomItemSlotSH;
import com.cleanroommc.modularui.widgets.slot.ModularSlot;

/**
 * Phantom slot handler for pattern entries.
 * <p>
 * An item on the cursor puts that item in, shift + left click clears the entry. Amounts are not changed by clicks or
 * the wheel: the middle click opens a window for the amount (see {@link PatternIngredientSlot}), the wheel with shift
 * picks another of the recipe's ingredients.
 */
public class PatternIngredientSlotSH extends PhantomItemSlotSH {

    public PatternIngredientSlotSH(ModularSlot slot) {
        super(slot);
    }

    @Override
    protected void phantomClick(MouseData mouseData, ItemStack cursorStack) {
        if (cursorStack != null) {
            super.phantomClick(mouseData, cursorStack);
        } else if (mouseData.mouseButton == 0 && mouseData.shift) {
            getSlot().putStack(null);
        }
    }

    @Override
    protected void phantomScroll(MouseData mouseData) {}
}
