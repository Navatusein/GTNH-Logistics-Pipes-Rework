package logisticspipes.crafting;

import java.util.LinkedHashMap;
import java.util.Map;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;
import net.minecraft.world.World;
import net.minecraftforge.fluids.FluidStack;

import logisticspipes.proxy.SimpleServiceLocator;
import logisticspipes.utils.FluidIdentifier;
import logisticspipes.utils.item.ItemIdentifier;
import logisticspipes.utils.item.ItemIdentifierInventory;

/**
 * Results the pipe took out of its machine before any order could take them.
 * <p>
 * A GT single block machine puts the first output of every recipe into the same output slot. Output that is still
 * wanted later (the surplus of a set a later slice counts on) but has no order right now would keep that slot taken,
 * and a different pattern of the same pipe could never finish its recipe there. So the pipe holds it here instead;
 * orders take from here before they look into the machine, and what nobody wants any more goes to storage.
 */
final class PatternOutputHolding {

    private static final String TAG = "patternOutputHolding";

    private final Map<ItemIdentifier, Integer> items = new LinkedHashMap<>();
    private final Map<FluidIdentifier, Integer> fluids = new LinkedHashMap<>();

    boolean isEmpty() {
        return items.isEmpty() && fluids.isEmpty();
    }

    Map<ItemIdentifier, Integer> items() {
        return items;
    }

    Map<FluidIdentifier, Integer> fluids() {
        return fluids;
    }

    void addItem(ItemIdentifier item, int amount) {
        if (amount > 0) {
            items.merge(item, amount, Integer::sum);
        }
    }

    void addFluid(FluidIdentifier fluid, int amount) {
        if (amount > 0) {
            fluids.merge(fluid, amount, Integer::sum);
        }
    }

    /** @return how many were taken, at most {@code max} */
    int takeItem(ItemIdentifier item, int max) {
        Integer held = items.get(item);
        if (held == null || max <= 0) {
            return 0;
        }
        int taken = Math.min(held, max);
        if (held == taken) {
            items.remove(item);
        } else {
            items.put(item, held - taken);
        }
        return taken;
    }

    /** @return how much was taken, at most {@code max} */
    int takeFluid(FluidIdentifier fluid, int max) {
        Integer held = fluids.get(fluid);
        if (held == null || max <= 0) {
            return 0;
        }
        int taken = Math.min(held, max);
        if (held == taken) {
            fluids.remove(fluid);
        } else {
            fluids.put(fluid, held - taken);
        }
        return taken;
    }

    void writeToNBT(NBTTagCompound tag) {
        if (isEmpty()) {
            tag.removeTag(TAG);
            return;
        }
        NBTTagCompound holding = new NBTTagCompound();
        NBTTagList itemList = new NBTTagList();
        for (Map.Entry<ItemIdentifier, Integer> entry : items.entrySet()) {
            NBTTagCompound itemTag = new NBTTagCompound();
            entry.getKey().makeNormalStack(1).writeToNBT(itemTag);
            itemTag.setInteger("amount", entry.getValue());
            itemList.appendTag(itemTag);
        }
        holding.setTag("items", itemList);
        NBTTagList fluidList = new NBTTagList();
        for (Map.Entry<FluidIdentifier, Integer> entry : fluids.entrySet()) {
            NBTTagCompound fluidTag = new NBTTagCompound();
            entry.getKey().makeFluidStack(1).writeToNBT(fluidTag);
            fluidTag.setInteger("amount", entry.getValue());
            fluidList.appendTag(fluidTag);
        }
        holding.setTag("fluids", fluidList);
        tag.setTag(TAG, holding);
    }

    void readFromNBT(NBTTagCompound tag) {
        items.clear();
        fluids.clear();
        if (!tag.hasKey(TAG)) {
            return;
        }
        NBTTagCompound holding = tag.getCompoundTag(TAG);
        NBTTagList itemList = holding.getTagList("items", 10);
        for (int i = 0; i < itemList.tagCount(); i++) {
            NBTTagCompound itemTag = itemList.getCompoundTagAt(i);
            ItemStack stack = ItemStack.loadItemStackFromNBT(itemTag);
            if (stack != null) {
                addItem(ItemIdentifier.get(stack), itemTag.getInteger("amount"));
            }
        }
        NBTTagList fluidList = holding.getTagList("fluids", 10);
        for (int i = 0; i < fluidList.tagCount(); i++) {
            NBTTagCompound fluidTag = fluidList.getCompoundTagAt(i);
            FluidStack fluid = FluidStack.loadFluidStackFromNBT(fluidTag);
            if (fluid != null) {
                addFluid(FluidIdentifier.get(fluid), fluidTag.getInteger("amount"));
            }
        }
    }

    /** Drops everything held, fluids as LP fluid containers, when the pipe is broken. */
    void dropContents(World world, int x, int y, int z) {
        for (Map.Entry<ItemIdentifier, Integer> entry : items.entrySet()) {
            int left = entry.getValue();
            int maxStack = Math.max(1, entry.getKey().getMaxStackSize());
            while (left > 0) {
                int count = Math.min(left, maxStack);
                ItemIdentifierInventory.dropItems(world, entry.getKey().makeNormalStack(count), x, y, z);
                left -= count;
            }
        }
        for (Map.Entry<FluidIdentifier, Integer> entry : fluids.entrySet()) {
            ItemIdentifierInventory.dropItems(
                    world,
                    SimpleServiceLocator.logisticsFluidManager
                            .getFluidContainer(entry.getKey().makeFluidStack(entry.getValue())).makeNormalStack(),
                    x,
                    y,
                    z);
        }
        items.clear();
        fluids.clear();
    }

    String describe() {
        if (isEmpty()) {
            return "<none>";
        }
        StringBuilder text = new StringBuilder();
        items.forEach((item, amount) -> text.append(amount).append("x ").append(item).append(", "));
        fluids.forEach((fluid, amount) -> text.append(amount).append("mB ").append(fluid).append(", "));
        return text.substring(0, text.length() - 2);
    }
}
