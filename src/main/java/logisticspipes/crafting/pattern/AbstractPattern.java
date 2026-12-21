package logisticspipes.crafting.pattern;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NBTTagCompound;
import net.minecraft.nbt.NBTTagList;

import logisticspipes.crafting.patternStack.IPatternStack;
import logisticspipes.crafting.patternStack.PatternFluidStack;
import logisticspipes.crafting.patternStack.PatternItemStack;
import logisticspipes.crafting.patternStack.PatternStackHelper;
import logisticspipes.utils.item.ItemIdentifierStack;
import logisticspipes.utils.string.ChatColor;
import logisticspipes.utils.string.StringUtils;
import lombok.Getter;
import lombok.NonNull;

@Getter
public abstract class AbstractPattern {

    private static final String MAIN_OUTPUT_TAG = "patternMainOutputSlot";
    private static final String ITEMS_TAG = "patternItems";
    private static final String SATELLITE_TARGETS_TAG = "patternSatelliteTargets";
    private static final String SATELLITE_TARGET_UUIDS_TAG = "patternSatelliteTargetUuids";
    private static final String FLUID_SATELLITE_TARGETS_TAG = "patternFluidSatelliteTargets";
    private static final String FLUID_SATELLITE_TARGET_UUIDS_TAG = "patternFluidSatelliteTargetUuids";
    private static final String BYPRODUCT_SATELLITE_TARGETS_TAG = "patternByproductSatelliteTargets";
    private static final String BYPRODUCT_SATELLITE_TARGET_UUIDS_TAG = "patternByproductSatelliteTargetUuids";
    private static final String FLUID_BYPRODUCT_SATELLITE_TARGETS_TAG = "patternFluidByproductSatelliteTargets";
    private static final String FLUID_BYPRODUCT_SATELLITE_TARGET_UUIDS_TAG = "patternFluidByproductSatelliteTargetUuids";
    // the flags for all ingredients of older patterns, converted to per ingredient settings on load
    private static final String LEGACY_ORE_DICT_SUBSTITUTION_TAG = "patternOreDictSubstitution";
    private static final String LEGACY_IGNORE_NBT_TAG = "patternIgnoreNbt";
    // per item ingredient: the ore dictionary name it takes (slot -> name), and a mask of the ones that ignore NBT
    private static final String INGREDIENT_ORE_NAMES_TAG = "patternIngredientOreNames";
    private static final String INGREDIENT_IGNORE_NBT_TAG = "patternIngredientIgnoreNbt";
    // per input slot: the other ingredients the imported recipe takes there, each with the amount it takes (slot ->
    // list of stacks). Like the AE pattern terminal, one of them is picked with shift + scroll
    private static final String INGREDIENT_ALTERNATIVES_TAG = "patternIngredientAlternatives";
    /** At most this many alternatives are kept per input slot. */
    public static final int MAX_ALTERNATIVES = 16;

    private final ItemStack patternStack;

    protected AbstractPattern(ItemStack patternStack) {
        this.patternStack = patternStack;
    }

    public abstract int getIngredientSlotCount();

    public abstract int getResultSlotCount();

    public int getResultSlotStart() {
        return getIngredientSlotCount();
    }

    public int getItemSlotCount() {
        return getIngredientSlotCount() + getResultSlotCount();
    }

    public List<IPatternStack> getAggregatedInputs() {
        return PatternStackHelper.aggregate(getInputs());
    }

    public List<IPatternStack> getAggregatedOutputs() {
        return PatternStackHelper.aggregate(getOutputs());
    }

    /** Uses the first populated output for patterns that have no explicit selection. */
    public int getMainOutputSlot() {
        if (patternStack != null && patternStack.hasTagCompound()
                && patternStack.getTagCompound().hasKey(MAIN_OUTPUT_TAG)) {
            int slot = patternStack.getTagCompound().getInteger(MAIN_OUTPUT_TAG);
            if (slot >= 0 && slot < getResultSlotCount()
                    && getPatternStackInSlot(getResultSlotStart() + slot) != null) {
                return slot;
            }
        }
        for (int slot = 0; slot < getResultSlotCount(); slot++) {
            if (getPatternStackInSlot(getResultSlotStart() + slot) != null) {
                return slot;
            }
        }
        return -1;
    }

    public void setMainOutputSlot(int slot) {
        if (patternStack != null && slot >= 0
                && slot < getResultSlotCount()
                && getPatternStackInSlot(getResultSlotStart() + slot) != null) {
            getOrCreateTag(patternStack).setInteger(MAIN_OUTPUT_TAG, slot);
        }
    }

    public List<IPatternStack> getCraftableOutputs() {
        IPatternStack main = getPatternStackInSlot(getResultSlotStart() + getMainOutputSlot());
        List<IPatternStack> outputs = new ArrayList<>();
        if (getMainOutputSlot() >= 0 && main != null) {
            outputs.add(main);
        }
        return outputs;
    }

    public List<ItemIdentifierStack> getAggregatedIngredients() {
        return toItemIdentifierStacks(getSolidPatternStacks(getAggregatedInputs()));
    }

    public List<PatternFluidStack> getAggregatedFluidIngredients() {
        return getFluidPatternStacks(getAggregatedInputs());
    }

    /**
     * Clears all item and fluid representations stored by this pattern.
     */
    public void clear() {
        if (patternStack != null && patternStack.hasTagCompound()) {
            patternStack.getTagCompound().removeTag(MAIN_OUTPUT_TAG);
        }
        for (int i = 0; i < getItemSlotCount(); i++) {
            setStackInSlot(i, null);
        }
        for (int i = 0; i < getIngredientSlotCount(); i++) {
            setSatelliteIdForInputSlot(i, 0);
            setFluidSatelliteIdForInputSlot(i, 0);
        }
        if (patternStack != null && patternStack.hasTagCompound()) {
            patternStack.getTagCompound().removeTag(INGREDIENT_ORE_NAMES_TAG);
            patternStack.getTagCompound().removeTag(INGREDIENT_IGNORE_NBT_TAG);
            patternStack.getTagCompound().removeTag(INGREDIENT_ALTERNATIVES_TAG);
        }
        for (int i = 0; i < getResultSlotCount(); i++) {
            setByproductSatelliteIdForOutputSlot(i, 0);
            setFluidByproductSatelliteIdForOutputSlot(i, 0);
        }
    }

    /**
     * Multiplies both item stack sizes and fluid amounts stored by this pattern.
     */
    public void multiply(int factor) {
        if (factor <= 1) {
            return;
        }
        // Keep all recipe ratios intact if any amount would exceed the supported range.
        for (int i = 0; i < getItemSlotCount(); i++) {
            IPatternStack stack = getPatternStackInSlot(i);
            if (stack != null && (long) stack.getAmount() * factor > Integer.MAX_VALUE) {
                return;
            }
        }
        for (int i = 0; i < getItemSlotCount(); i++) {
            IPatternStack stack = getPatternStackInSlot(i);
            if (stack != null) {
                IPatternStack copy = stack.copy();
                copy.addAmount(stack.getAmount() * (factor - 1));
                setPatternStackInSlot(i, copy);
            }
        }
        for (int slot = 0; slot < getIngredientSlotCount(); slot++) {
            List<IPatternStack> alternatives = getAlternativesForInputSlot(slot);
            if (alternatives.isEmpty()) {
                continue;
            }
            List<IPatternStack> scaled = new ArrayList<>();
            for (IPatternStack alternative : alternatives) {
                if ((long) alternative.getAmount() * factor > Integer.MAX_VALUE) {
                    scaled = null;
                    break;
                }
                IPatternStack copy = alternative.copy();
                copy.addAmount(alternative.getAmount() * (factor - 1));
                scaled.add(copy);
            }
            setAlternativesForInputSlot(slot, scaled);
        }
    }

    public ItemStack getStackInSlot(int slot) {
        IPatternStack stack = getPatternStackInSlot(slot);
        return stack == null ? null : stack.makePatternStack();
    }

    public IPatternStack getPatternStackInSlot(int slot) {
        if (patternStack == null || slot < 0 || slot >= getItemSlotCount() || !patternStack.hasTagCompound()) {
            return null;
        }
        NBTTagList list = patternStack.getTagCompound().getTagList(ITEMS_TAG, 10);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound tag = list.getCompoundTagAt(i);
            if (tag.getInteger("slot") == slot) {
                IPatternStack stack = IPatternStack.readFromNBT(tag);
                if (stack instanceof PatternItemStack item && slot < getIngredientSlotCount()) {
                    item.withSubstitution(getOreNameForInputSlot(slot), isIgnoreNbtForInputSlot(slot));
                }
                return stack;
            }
        }
        return null;
    }

    public void setStackInSlot(int slot, ItemStack stack) {
        setPatternStackInSlot(slot, IPatternStack.fromItemStack(stack));
    }

    public void setPatternStackInSlot(int slot, IPatternStack stack) {
        if (patternStack == null || slot < 0 || slot >= getItemSlotCount()) {
            return;
        }
        if (slot < getIngredientSlotCount() && !sameItem(getPatternStackInSlot(slot), stack)) {
            // another ingredient: what the old one could be substituted by doesn't fit it
            setOreNameForInputSlot(slot, null);
            setIgnoreNbtForInputSlot(slot, false);
        }
        if (slot < getIngredientSlotCount() && indexOfAlternative(getAlternativesForInputSlot(slot), stack) < 0) {
            // not one of the recipe's choices any more
            setAlternativesForInputSlot(slot, null);
        }
        NBTTagCompound root = getOrCreateTag(patternStack);
        NBTTagList oldList = root.getTagList(ITEMS_TAG, 10);
        NBTTagList newList = new NBTTagList();
        for (int i = 0; i < oldList.tagCount(); i++) {
            NBTTagCompound tag = oldList.getCompoundTagAt(i);
            if (tag.getInteger("slot") != slot) {
                newList.appendTag(tag);
            }
        }
        if (stack != null && stack.getAmount() > 0) {
            NBTTagCompound tag = new NBTTagCompound();
            stack.writeToNBT(tag);
            tag.setInteger("slot", slot);
            newList.appendTag(tag);
        }
        root.setTag(ITEMS_TAG, newList);
        if ((stack == null || stack.getAmount() <= 0) && root.hasKey(MAIN_OUTPUT_TAG)
                && root.getInteger(MAIN_OUTPUT_TAG) == slot - getResultSlotStart()) {
            root.removeTag(MAIN_OUTPUT_TAG);
        }
    }

    private static boolean sameItem(IPatternStack a, IPatternStack b) {
        ItemIdentifierStack itemA = PatternStackHelper.asSolidStack(a);
        ItemIdentifierStack itemB = PatternStackHelper.asSolidStack(b);
        return itemA != null && itemB != null && itemA.getItem().equals(itemB.getItem());
    }

    /**
     * @return the ore dictionary name the item ingredient in that input slot takes any item of, null if only the item
     *         itself
     */
    public String getOreNameForInputSlot(int slot) {
        if (patternStack == null || !patternStack.hasTagCompound()) {
            return null;
        }
        NBTTagCompound names = patternStack.getTagCompound().getCompoundTag(INGREDIENT_ORE_NAMES_TAG);
        String name = names.getString(Integer.toString(slot));
        return name.isEmpty() ? null : name;
    }

    public void setOreNameForInputSlot(int slot, String oreName) {
        if (patternStack == null || slot < 0 || slot >= getIngredientSlotCount()) {
            return;
        }
        NBTTagCompound root = getOrCreateTag(patternStack);
        NBTTagCompound names = root.getCompoundTag(INGREDIENT_ORE_NAMES_TAG);
        if (oreName == null || oreName.isEmpty()) {
            names.removeTag(Integer.toString(slot));
        } else {
            names.setString(Integer.toString(slot), oreName);
        }
        if (names.hasNoTags()) {
            root.removeTag(INGREDIENT_ORE_NAMES_TAG);
        } else {
            root.setTag(INGREDIENT_ORE_NAMES_TAG, names);
        }
    }

    /**
     * @return whether the item ingredient in that input slot takes the same item with any NBT
     */
    public boolean isIgnoreNbtForInputSlot(int slot) {
        return patternStack != null && patternStack.hasTagCompound()
                && slot >= 0
                && slot < 32
                && (patternStack.getTagCompound().getInteger(INGREDIENT_IGNORE_NBT_TAG) & (1 << slot)) != 0;
    }

    public void setIgnoreNbtForInputSlot(int slot, boolean ignoreNbt) {
        if (patternStack == null || slot < 0 || slot >= getIngredientSlotCount() || slot >= 32) {
            return;
        }
        NBTTagCompound root = getOrCreateTag(patternStack);
        int mask = root.getInteger(INGREDIENT_IGNORE_NBT_TAG);
        mask = ignoreNbt ? mask | 1 << slot : mask & ~(1 << slot);
        if (mask == 0) {
            root.removeTag(INGREDIENT_IGNORE_NBT_TAG);
        } else {
            root.setInteger(INGREDIENT_IGNORE_NBT_TAG, mask);
        }
    }

    /**
     * @return the ingredients the imported recipe takes in that input slot, the one in the slot among them; empty if
     *         the recipe takes only one
     */
    public List<IPatternStack> getAlternativesForInputSlot(int slot) {
        if (patternStack == null || !patternStack.hasTagCompound()) {
            return Collections.emptyList();
        }
        NBTTagCompound all = patternStack.getTagCompound().getCompoundTag(INGREDIENT_ALTERNATIVES_TAG);
        NBTTagList list = all.getTagList(Integer.toString(slot), 10);
        List<IPatternStack> alternatives = new ArrayList<>(list.tagCount());
        for (int i = 0; i < list.tagCount(); i++) {
            IPatternStack stack = IPatternStack.readFromNBT(list.getCompoundTagAt(i));
            if (stack != null) {
                alternatives.add(stack);
            }
        }
        return alternatives;
    }

    /**
     * @param alternatives null or fewer than two to keep none
     */
    public void setAlternativesForInputSlot(int slot, List<IPatternStack> alternatives) {
        if (patternStack == null || slot < 0 || slot >= getIngredientSlotCount()) {
            return;
        }
        NBTTagCompound root = getOrCreateTag(patternStack);
        NBTTagCompound all = root.getCompoundTag(INGREDIENT_ALTERNATIVES_TAG);
        if (alternatives == null || alternatives.size() < 2) {
            all.removeTag(Integer.toString(slot));
        } else {
            NBTTagList list = new NBTTagList();
            for (int i = 0; i < alternatives.size() && i < MAX_ALTERNATIVES; i++) {
                NBTTagCompound tag = new NBTTagCompound();
                alternatives.get(i).writeToNBT(tag);
                list.appendTag(tag);
            }
            all.setTag(Integer.toString(slot), list);
        }
        if (all.hasNoTags()) {
            root.removeTag(INGREDIENT_ALTERNATIVES_TAG);
        } else {
            root.setTag(INGREDIENT_ALTERNATIVES_TAG, all);
        }
    }

    /**
     * Puts the next (or previous) of the recipe's alternatives into that input slot, with the amount the recipe takes
     * of it.
     *
     * @return whether the slot changed
     */
    public boolean cycleAlternative(int slot, int direction) {
        List<IPatternStack> alternatives = getAlternativesForInputSlot(slot);
        if (alternatives.size() < 2) {
            return false;
        }
        int index = indexOfAlternative(alternatives, getPatternStackInSlot(slot));
        int next = index < 0 ? 0 : Math.floorMod(index + Integer.signum(direction), alternatives.size());
        setPatternStackInSlot(slot, alternatives.get(next).copy());
        return true;
    }

    /**
     * @return where the item or fluid of that stack is among the alternatives, whatever its amount; -1 if not there
     */
    public static int indexOfAlternative(List<IPatternStack> alternatives, IPatternStack stack) {
        if (stack == null) {
            return -1;
        }
        for (int i = 0; i < alternatives.size(); i++) {
            IPatternStack alternative = alternatives.get(i);
            ItemIdentifierStack item = PatternStackHelper.asSolidStack(alternative);
            if (item != null ? sameItem(alternative, stack)
                    : PatternStackHelper.asFluid(alternative) != null
                            && PatternStackHelper.asFluid(alternative).equals(PatternStackHelper.asFluid(stack))) {
                return i;
            }
        }
        return -1;
    }

    /**
     * @return whether any item ingredient may be substituted by another item
     */
    public boolean hasIngredientSubstitutions() {
        for (int slot = 0; slot < getIngredientSlotCount(); slot++) {
            if (getOreNameForInputSlot(slot) != null || isIgnoreNbtForInputSlot(slot)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Older patterns had one OreDict and one ignore NBT flag for all ingredients. They become the settings of every
     * item ingredient: its first ore dictionary name (as the old flag took any name the item has, that is the closest)
     * and ignoring NBT.
     */
    void convertLegacySubstitutionFlags() {
        if (patternStack == null || !patternStack.hasTagCompound()) {
            return;
        }
        NBTTagCompound root = patternStack.getTagCompound();
        boolean oreDict = root.getBoolean(LEGACY_ORE_DICT_SUBSTITUTION_TAG);
        boolean ignoreNbt = root.getBoolean(LEGACY_IGNORE_NBT_TAG);
        if (!root.hasKey(LEGACY_ORE_DICT_SUBSTITUTION_TAG) && !root.hasKey(LEGACY_IGNORE_NBT_TAG)) {
            return;
        }
        root.removeTag(LEGACY_ORE_DICT_SUBSTITUTION_TAG);
        root.removeTag(LEGACY_IGNORE_NBT_TAG);
        for (int slot = 0; slot < getIngredientSlotCount(); slot++) {
            ItemIdentifierStack item = PatternStackHelper.asSolidStack(getPatternStackInSlot(slot));
            if (item == null) {
                continue;
            }
            if (oreDict && item.getItem().getDictIdentifiers() != null) {
                List<String> names = item.getItem().getDictIdentifiers().getNames();
                if (!names.isEmpty()) {
                    setOreNameForInputSlot(slot, names.get(0));
                }
            }
            if (ignoreNbt) {
                setIgnoreNbtForInputSlot(slot, true);
            }
        }
    }

    public int getSatelliteIdForInputSlot(int slot) {
        return getSatelliteId(slot, SATELLITE_TARGETS_TAG, getIngredientSlotCount());
    }

    public String getSatelliteUuidForInputSlot(int slot) {
        return getSatelliteUuid(slot, SATELLITE_TARGET_UUIDS_TAG, getIngredientSlotCount());
    }

    public void setSatelliteIdForInputSlot(int slot, int satelliteId) {
        setSatelliteTargetForInputSlot(slot, satelliteId, "");
    }

    public void setSatelliteTargetForInputSlot(int slot, int satelliteId, String satelliteUuid) {
        setSatelliteTarget(
                slot,
                satelliteId,
                satelliteUuid,
                SATELLITE_TARGETS_TAG,
                SATELLITE_TARGET_UUIDS_TAG,
                getIngredientSlotCount());
    }

    public int getFluidSatelliteIdForInputSlot(int slot) {
        return getSatelliteId(slot, FLUID_SATELLITE_TARGETS_TAG, getIngredientSlotCount());
    }

    public String getFluidSatelliteUuidForInputSlot(int slot) {
        return getSatelliteUuid(slot, FLUID_SATELLITE_TARGET_UUIDS_TAG, getIngredientSlotCount());
    }

    public void setFluidSatelliteIdForInputSlot(int slot, int satelliteId) {
        setFluidSatelliteTargetForInputSlot(slot, satelliteId, "");
    }

    public void setFluidSatelliteTargetForInputSlot(int slot, int satelliteId, String satelliteUuid) {
        setSatelliteTarget(
                slot,
                satelliteId,
                satelliteUuid,
                FLUID_SATELLITE_TARGETS_TAG,
                FLUID_SATELLITE_TARGET_UUIDS_TAG,
                getIngredientSlotCount());
    }

    public int getByproductSatelliteIdForOutputSlot(int slot) {
        return getSatelliteId(slot, BYPRODUCT_SATELLITE_TARGETS_TAG, getResultSlotCount());
    }

    public String getByproductSatelliteUuidForOutputSlot(int slot) {
        return getSatelliteUuid(slot, BYPRODUCT_SATELLITE_TARGET_UUIDS_TAG, getResultSlotCount());
    }

    public void setByproductSatelliteIdForOutputSlot(int slot, int satelliteId) {
        setByproductSatelliteTargetForOutputSlot(slot, satelliteId, "");
    }

    public void setByproductSatelliteTargetForOutputSlot(int slot, int satelliteId, String satelliteUuid) {
        setSatelliteTarget(
                slot,
                satelliteId,
                satelliteUuid,
                BYPRODUCT_SATELLITE_TARGETS_TAG,
                BYPRODUCT_SATELLITE_TARGET_UUIDS_TAG,
                getResultSlotCount());
    }

    public int getFluidByproductSatelliteIdForOutputSlot(int slot) {
        return getSatelliteId(slot, FLUID_BYPRODUCT_SATELLITE_TARGETS_TAG, getResultSlotCount());
    }

    public String getFluidByproductSatelliteUuidForOutputSlot(int slot) {
        return getSatelliteUuid(slot, FLUID_BYPRODUCT_SATELLITE_TARGET_UUIDS_TAG, getResultSlotCount());
    }

    public void setFluidByproductSatelliteIdForOutputSlot(int slot, int satelliteId) {
        setFluidByproductSatelliteTargetForOutputSlot(slot, satelliteId, "");
    }

    public void setFluidByproductSatelliteTargetForOutputSlot(int slot, int satelliteId, String satelliteUuid) {
        setSatelliteTarget(
                slot,
                satelliteId,
                satelliteUuid,
                FLUID_BYPRODUCT_SATELLITE_TARGETS_TAG,
                FLUID_BYPRODUCT_SATELLITE_TARGET_UUIDS_TAG,
                getResultSlotCount());
    }

    private int getSatelliteId(int slot, String targetTag, int slotCount) {
        if (patternStack == null || slot < 0 || slot >= slotCount || !patternStack.hasTagCompound()) {
            return 0;
        }
        int[] targets = patternStack.getTagCompound().getIntArray(targetTag);
        return slot < targets.length ? Math.max(0, targets[slot]) : 0;
    }

    private String getSatelliteUuid(int slot, String uuidTag, int slotCount) {
        if (patternStack == null || slot < 0 || slot >= slotCount || !patternStack.hasTagCompound()) {
            return "";
        }
        NBTTagCompound targets = patternStack.getTagCompound().getCompoundTag(uuidTag);
        return targets.getString(Integer.toString(slot));
    }

    private void setSatelliteTarget(int slot, int satelliteId, String satelliteUuid, String targetTag, String uuidTag,
            int slotCount) {
        if (patternStack == null || slot < 0 || slot >= slotCount) {
            return;
        }
        NBTTagCompound root = getOrCreateTag(patternStack);
        int[] existing = root.getIntArray(targetTag);
        int[] targets = new int[slotCount];
        System.arraycopy(existing, 0, targets, 0, Math.min(existing.length, targets.length));
        targets[slot] = Math.max(0, satelliteId);
        root.setIntArray(targetTag, targets);
        NBTTagCompound uuidTargets = root.getCompoundTag(uuidTag);
        if (satelliteUuid == null || satelliteUuid.isEmpty()) {
            uuidTargets.removeTag(Integer.toString(slot));
        } else {
            uuidTargets.setString(Integer.toString(slot), satelliteUuid);
        }
        root.setTag(uuidTag, uuidTargets);
    }

    public List<IPatternStack> getInputs() {
        return readPatternRange(0, getIngredientSlotCount());
    }

    public List<IPatternStack> getOutputs() {
        return readPatternRange(getResultSlotStart(), getItemSlotCount());
    }

    public List<ItemIdentifierStack> getIngredients() {
        return toItemIdentifierStacks(readSolidRange(0, getIngredientSlotCount()));
    }

    public List<ItemIdentifierStack> getResults() {
        return toItemIdentifierStacks(readSolidRange(getResultSlotStart(), getItemSlotCount()));
    }

    public List<PatternFluidStack> getFluidIngredients() {
        return readFluidRange(0, getIngredientSlotCount());
    }

    public List<PatternFluidStack> getFluidResults() {
        return readFluidRange(getResultSlotStart(), getItemSlotCount());
    }

    public void setFluidIngredients(List<PatternFluidStack> fluids) {
        setFluidStacksInRange(0, getIngredientSlotCount(), fluids);
    }

    public void setFluidResults(List<PatternFluidStack> fluids) {
        setFluidStacksInRange(getResultSlotStart(), getItemSlotCount(), fluids);
    }

    public ItemStack getPrimaryResultStack() {
        List<IPatternStack> outputs = getCraftableOutputs();
        if (!outputs.isEmpty()) {
            return outputs.get(0).makeDisplayItemStack();
        }
        return null;
    }

    public boolean isConfigured() {
        boolean hasInputs = !getInputs().isEmpty();
        boolean hasResults = !getOutputs().isEmpty();
        return hasInputs && hasResults;
    }

    public void addTooltipInformation(List<String> tooltip) {
        List<IPatternStack> outputs = getOutputs();
        if (outputs.isEmpty()) {
            return;
        }
        tooltip.add(ChatColor.AQUA + "Main output:");
        // the colours of the AE pattern tooltip: aqua headers, white amounts, green names
        addPatternStacksToTooltip(tooltip, getCraftableOutputs(), ChatColor.GREEN);
        List<IPatternStack> byproducts = new ArrayList<>();
        for (int slot = 0; slot < getResultSlotCount(); slot++) {
            IPatternStack output = getPatternStackInSlot(getResultSlotStart() + slot);
            if (slot != getMainOutputSlot() && output != null) {
                byproducts.add(output);
            }
        }
        if (!byproducts.isEmpty()) {
            tooltip.add(ChatColor.AQUA + "Byproducts:");
            addPatternStacksToTooltip(tooltip, byproducts, ChatColor.GREEN);
        }
        if (!getInputs().isEmpty()) {
            StringUtils.addShiftAction(tooltip, () -> {
                tooltip.add(ChatColor.AQUA + "Ingredients:");
                addPatternStacksToTooltip(tooltip, getAggregatedInputs(), ChatColor.GREEN);
            });
        }
        tooltip.add(
                ChatColor.YELLOW + "Using Substitutions: "
                        + ChatColor.WHITE
                        + (hasIngredientSubstitutions() ? "Yes" : "No"));
    }

    private void addPatternStacksToTooltip(List<String> tooltip, List<IPatternStack> stacks, ChatColor color) {
        for (IPatternStack stack : stacks) {
            if (stack instanceof PatternFluidStack) {
                tooltip.add(
                        "  " + ChatColor.WHITE
                                + stack.getAmount()
                                + "mB "
                                + color
                                + ((PatternFluidStack) stack).makeFluidStack().getLocalizedName());
            } else {
                ItemStack normalStack = stack.makeDisplayItemStack();
                String line = "  " + ChatColor.WHITE
                        + normalStack.stackSize
                        + " "
                        + color
                        + normalStack.getDisplayName();
                if (stack instanceof PatternItemStack item && item.getOreName() != null) {
                    line += ChatColor.GRAY + " (" + item.getOreName() + ")";
                }
                if (stack instanceof PatternItemStack item && item.isIgnoreNbt()) {
                    line += ChatColor.GRAY + " (any NBT)";
                }
                tooltip.add(line);
            }
        }
    }

    private List<ItemIdentifierStack> toItemIdentifierStacks(List<PatternItemStack> stacks) {
        List<ItemIdentifierStack> result = new ArrayList<>();
        for (PatternItemStack stack : stacks) {
            result.add(stack.getItemIdentifierStack().clone());
        }
        return result;
    }

    private List<PatternItemStack> getSolidPatternStacks(List<IPatternStack> stacks) {
        List<PatternItemStack> result = new ArrayList<>();
        for (IPatternStack stack : stacks) {
            if (stack instanceof PatternItemStack) {
                result.add(((PatternItemStack) stack).copy());
            }
        }
        return result;
    }

    private List<PatternFluidStack> getFluidPatternStacks(List<IPatternStack> stacks) {
        List<PatternFluidStack> result = new ArrayList<>();
        for (IPatternStack stack : stacks) {
            if (stack instanceof PatternFluidStack) {
                result.add(((PatternFluidStack) stack).copy());
            }
        }
        return result;
    }

    private List<PatternFluidStack> readFluidRange(int start, int end) {
        List<PatternFluidStack> fluids = new ArrayList<>();
        for (int slot = start; slot < end; slot++) {
            IPatternStack stack = getPatternStackInSlot(slot);
            if (stack instanceof PatternFluidStack && stack.getAmount() > 0) {
                fluids.add((PatternFluidStack) stack);
            }
        }
        return fluids;
    }

    private List<PatternItemStack> readSolidRange(int start, int end) {
        List<PatternItemStack> stacks = new ArrayList<>();
        for (int slot = start; slot < end; slot++) {
            IPatternStack stack = getPatternStackInSlot(slot);
            if (stack instanceof PatternItemStack && stack.getAmount() > 0) {
                stacks.add((PatternItemStack) stack);
            }
        }
        return stacks;
    }

    private List<IPatternStack> readPatternRange(int start, int end) {
        List<IPatternStack> stacks = new ArrayList<>();
        for (int slot = start; slot < end; slot++) {
            IPatternStack stack = getPatternStackInSlot(slot);
            if (stack != null && stack.getAmount() > 0) {
                stacks.add(stack);
            }
        }
        return stacks;
    }

    private void setFluidStacksInRange(int start, int end, List<PatternFluidStack> fluids) {
        int fluidIndex = 0;
        for (int slot = start; slot < end; slot++) {
            IPatternStack existing = getPatternStackInSlot(slot);
            if (existing != null && !(existing instanceof PatternFluidStack)) {
                continue;
            }
            PatternFluidStack fluid = fluidIndex < fluids.size() ? fluids.get(fluidIndex++) : null;
            setPatternStackInSlot(slot, fluid);
        }
    }

    private NBTTagCompound getOrCreateTag(ItemStack stack) {
        if (!stack.hasTagCompound()) {
            stack.setTagCompound(new NBTTagCompound());
        }
        return stack.getTagCompound();
    }

    /** Checks the entire import before any existing contents are cleared. */
    public boolean canSetInputsAndOutputs(List<IPatternStack> inputs, List<Integer> indices,
            List<IPatternStack> outputs) {
        if (inputs == null || indices == null
                || outputs == null
                || inputs.size() != indices.size()
                || inputs.size() > getIngredientSlotCount()
                || outputs.size() > getResultSlotCount())
            return false;
        boolean[] occupied = new boolean[getIngredientSlotCount()];
        for (int i = 0; i < inputs.size(); i++) {
            Integer slot = indices.get(i);
            if (slot == null || slot < 0 || slot >= occupied.length || occupied[slot]) return false;
            IPatternStack input = inputs.get(i);
            if (input == null || input.getAmount() <= 0) return false;
            occupied[slot] = true;
        }
        for (IPatternStack output : outputs) {
            if (output == null || output.getAmount() <= 0) return false;
        }
        return true;
    }

    /** Replaces a complete recipe, preserving the supplied input slot positions. Invalid imports leave it unchanged. */
    public void setInputsAndOutputs(@NonNull List<IPatternStack> inputs, @NonNull List<Integer> indices,
            @NonNull List<IPatternStack> outputs) {
        setInputsAndOutputs(inputs, indices, null, outputs);
    }

    /**
     * @param alternatives per input, the other ingredients the recipe takes there (with the input among them); null for
     *                     none
     */
    public void setInputsAndOutputs(@NonNull List<IPatternStack> inputs, @NonNull List<Integer> indices,
            List<List<IPatternStack>> alternatives, @NonNull List<IPatternStack> outputs) {
        if (!canSetInputsAndOutputs(inputs, indices, outputs)) return;
        clear();
        for (int i = 0; i < inputs.size(); i++) {
            setPatternStackInSlot(indices.get(i), inputs.get(i));
            if (alternatives != null && i < alternatives.size()) {
                setAlternativesForInputSlot(indices.get(i), alternatives.get(i));
            }
        }
        for (int i = 0; i < outputs.size(); i++) {
            setPatternStackInSlot(getResultSlotStart() + i, outputs.get(i));
        }
    }
}
