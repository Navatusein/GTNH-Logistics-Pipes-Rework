package logisticspipes.crafting.patternStack;

import java.util.Objects;

import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;

import logisticspipes.utils.item.ItemIdentifier;
import logisticspipes.utils.item.ItemIdentifierStack;

public class PatternItemStack implements IPatternStack {

    /**
     * Vanilla stores {@code Count} as a byte, so amounts above 127 wrap on save. The real amount is written as an int
     * next to it and preferred on load.
     */
    private static final String AMOUNT_TAG = "lpCount";

    private final ItemIdentifierStack stack;
    // how a pattern ingredient may be substituted: any item with this ore dictionary name, and/or the same item with
    // any NBT. Only on the ingredients a pattern hands out, never saved with the stack
    private String oreName;
    private boolean ignoreNbt;

    public PatternItemStack(ItemIdentifierStack stack) {
        this.stack = stack;
    }

    /**
     * @return this ingredient, taking items with that ore dictionary name (null for none) and the same item with any
     *         NBT if {@code ignoreNbt}
     */
    public PatternItemStack withSubstitution(String oreName, boolean ignoreNbt) {
        this.oreName = oreName == null || oreName.isEmpty() ? null : oreName;
        this.ignoreNbt = ignoreNbt;
        return this;
    }

    public String getOreName() {
        return oreName;
    }

    public boolean isIgnoreNbt() {
        return ignoreNbt;
    }

    public boolean hasSubstitution() {
        return oreName != null || ignoreNbt;
    }

    /**
     * @return whether that item may be used for this ingredient: the item itself, or a substitute it allows
     */
    public boolean acceptsItem(ItemIdentifier item) {
        if (item == null) {
            return false;
        }
        if (stack.getItem().equals(item)) {
            return true;
        }
        if (ignoreNbt && stack.getItem().equalsWithoutNBT(item)) {
            return true;
        }
        return oreName != null && item.getDictIdentifiers() != null && item.getDictIdentifiers().hasName(oreName);
    }

    public static PatternItemStack fromItemStack(ItemStack stack) {
        if (stack == null || stack.stackSize <= 0) {
            return null;
        }
        return new PatternItemStack(ItemIdentifierStack.getFromStack(stack));
    }

    public static PatternItemStack readFromNBT(NBTTagCompound tag) {
        ItemIdentifierStack stack = readItem(tag);
        return stack == null || stack.getStackSize() <= 0 ? null : new PatternItemStack(stack);
    }

    /**
     * Writes an item stack of any amount; see {@link #readItem(NBTTagCompound)}.
     */
    public static void writeItem(NBTTagCompound tag, ItemIdentifierStack stack) {
        stack.makeNormalStack().writeToNBT(tag);
        tag.setInteger(AMOUNT_TAG, stack.getStackSize());
    }

    /**
     * Reads a stack written by {@link #writeItem}, or a plain vanilla stack from older saves.
     * <p>
     * Patterns saved by the crafting_rework_2 branch store the amount as an int {@code Count} instead of
     * {@link #AMOUNT_TAG}; {@code getInteger} reads both that and the vanilla byte.
     */
    public static ItemIdentifierStack readItem(NBTTagCompound tag) {
        ItemStack stack = ItemStack.loadItemStackFromNBT(tag);
        if (stack == null) {
            return null;
        }
        stack.stackSize = tag.hasKey(AMOUNT_TAG) ? tag.getInteger(AMOUNT_TAG) : tag.getInteger("Count");
        return ItemIdentifierStack.getFromStack(stack);
    }

    public ItemIdentifierStack getItemIdentifierStack() {
        return stack;
    }

    @Override
    public int getAmount() {
        return stack.getStackSize();
    }

    @Override
    public void addAmount(int amount) {
        stack.setStackSize(stack.getStackSize() + amount);
    }

    @Override
    public boolean canMerge(IPatternStack other) {
        return other instanceof PatternItemStack otherItem && stack.getItem().equals(otherItem.stack.getItem())
                && Objects.equals(oreName, otherItem.oreName)
                && ignoreNbt == otherItem.ignoreNbt;
    }

    @Override
    public PatternItemStack copy() {
        return new PatternItemStack(stack.clone()).withSubstitution(oreName, ignoreNbt);
    }

    @Override
    public ItemStack makePatternStack() {
        return stack.makeNormalStack();
    }

    @Override
    public ItemStack makeDisplayItemStack() {
        return makePatternStack();
    }

    @Override
    public void writeToNBT(NBTTagCompound tag) {
        writeItem(tag, stack);
        tag.setString(TYPE_TAG, TYPE_SOLID);
    }

    @Override
    public String toString() {
        return stack.toString();
    }

    @Override
    public Item getItem() {
        return stack.getItem().item;
    }
}
