package logisticspipes.request.resources;

import java.io.IOException;
import java.util.BitSet;

import net.minecraft.item.ItemStack;

import com.google.common.base.Objects;

import logisticspipes.interfaces.routing.IRequestItems;
import logisticspipes.network.LPDataInputStream;
import logisticspipes.network.LPDataOutputStream;
import logisticspipes.routing.IRouter;
import logisticspipes.utils.item.ItemIdentifier;
import logisticspipes.utils.item.ItemIdentifierStack;
import logisticspipes.utils.string.ChatColor;

public class DictResource implements IResource {

    public ItemIdentifierStack stack;
    private final IRequestItems requester;

    // match all items with same oredict name
    public boolean use_od = false;
    // match all items with same id
    public boolean ignore_dmg = false;
    // match all items with same id and damage
    public boolean ignore_nbt = false;
    // match all items with same oredict prefix
    public boolean use_category = false;
    // require one concrete item identity to satisfy this resource
    public boolean match_same_item = false;
    // with use_od: only items that have this ore dictionary name, instead of any name the item shares
    public String ore_name = null;

    public DictResource(ItemIdentifierStack stack, IRequestItems requester) {
        this.stack = stack;
        this.requester = requester;
    }

    public DictResource(LPDataInputStream data) throws IOException {
        stack = data.readItemIdentifierStack();
        requester = null;
        BitSet bits = data.readBitSet();
        use_od = bits.get(0);
        ignore_dmg = bits.get(1);
        ignore_nbt = bits.get(2);
        use_category = bits.get(3);
        match_same_item = bits.get(4);
        ore_name = bits.get(5) ? data.readUTF() : null;
    }

    @Override
    public void writeData(LPDataOutputStream data) throws IOException {
        data.writeItemIdentifierStack(stack);
        BitSet bits = new BitSet();
        bits.set(0, use_od);
        bits.set(1, ignore_dmg);
        bits.set(2, ignore_nbt);
        bits.set(3, use_category);
        bits.set(4, match_same_item);
        bits.set(5, ore_name != null);
        data.writeBitSet(bits);
        if (ore_name != null) {
            data.writeUTF(ore_name);
        }
    }

    @Override
    public ItemIdentifier getAsItem() {
        return stack.getItem();
    }

    @Override
    public int getRequestedAmount() {
        return stack.getStackSize();
    }

    @Override
    public boolean matches(ItemIdentifier other, MatchSettings settings) {
        if (use_od && ore_name != null
                && other.getDictIdentifiers() != null
                && other.getDictIdentifiers().hasName(ore_name)) {
            return true;
        }
        if ((use_od && ore_name == null) || use_category) {
            if (stack.getItem().getDictIdentifiers() != null && other.getDictIdentifiers() != null) {
                if (stack.getItem().getDictIdentifiers().canMatch(other.getDictIdentifiers(), true, use_category)) {
                    return true;
                }
            }
        }
        ItemStack stack_n = stack.makeNormalStack();
        ItemStack other_n = other.makeNormalStack(1);
        if (stack_n.getItem() != other_n.getItem()) {
            return false;
        }
        if (stack_n.getItemDamage() != other_n.getItemDamage()) {
            if (stack_n.getHasSubtypes()) {
                return false;
            } else if (!ignore_dmg) {
                return false;
            }
        }
        if (ignore_nbt) {
            return true;
        }
        if (stack_n.hasTagCompound() ^ other_n.hasTagCompound()) {
            return false;
        }
        if (!stack_n.hasTagCompound()) {
            return true;
        }
        return ItemStack.areItemStackTagsEqual(stack_n, other_n);
    }

    @Override
    public IRouter getRouter() {
        return requester.getRouter();
    }

    @Override
    public IResource clone(int multiplier) {
        ItemIdentifierStack stack = this.stack.clone();
        stack.setStackSize(stack.getStackSize() * multiplier);
        DictResource clone = new DictResource(stack, requester);
        clone.copyFlagsFrom(this);
        return clone;
    }

    private void copyFlagsFrom(DictResource other) {
        use_od = other.use_od;
        ignore_dmg = other.ignore_dmg;
        ignore_nbt = other.ignore_nbt;
        use_category = other.use_category;
        match_same_item = other.match_same_item;
        ore_name = other.ore_name;
    }

    public DictResource clone() {
        DictResource clone = new DictResource(this.stack.clone(), requester);
        clone.copyFlagsFrom(this);
        return clone;
    }

    public IRequestItems getTarget() {
        return requester;
    }

    public ItemIdentifier getItem() {
        return stack.getItem();
    }

    public ItemIdentifierStack getItemStack() {
        return stack;
    }

    @Override
    public boolean mergeForDisplay(IResource resource, int withAmount) {
        if (resource instanceof DictResource) {
            if (((DictResource) resource).use_od == use_od && ((DictResource) resource).ignore_dmg == ignore_dmg
                    && ((DictResource) resource).ignore_nbt == ignore_nbt
                    && ((DictResource) resource).use_category == use_category
                    && Objects.equal(((DictResource) resource).ore_name, ore_name)
                    && ((DictResource) resource).getItem().equals(getItem())) {
                stack.setStackSize(stack.getStackSize() + withAmount);
                return true;
            }
        }
        return false;
    }

    @Override
    public IResource copyForDisplayWith(int amount) {
        ItemIdentifierStack stack = this.stack.clone();
        stack.setStackSize(amount);
        DictResource clone = new DictResource(stack, requester);
        clone.copyFlagsFrom(this);
        return clone;
    }

    private Object ccObject;

    @Override
    public void setCCType(Object type) {
        ccObject = type;
    }

    @Override
    public Object getCCType() {
        return ccObject;
    }

    @Override
    public String getDisplayText(ColorCode code) {
        StringBuilder builder = new StringBuilder();
        builder.append(ChatColor.GRAY);
        builder.append("{");
        if (code != ColorCode.NONE) {
            builder.append(code == ColorCode.MISSING ? ChatColor.RED : ChatColor.GREEN);
        }
        builder.append(stack.getFriendlyName());
        if (code != ColorCode.NONE) {
            builder.append(ChatColor.GRAY);
        }
        builder.append(" [");
        builder.append(use_od ? ChatColor.GREEN : ChatColor.RED);
        builder.append(ore_name != null ? ore_name : "OreDict");
        builder.append(ChatColor.GRAY);
        builder.append(", ");
        builder.append(use_category ? ChatColor.GREEN : ChatColor.RED);
        builder.append("OreCat");
        builder.append(ChatColor.GRAY);
        builder.append(", ");
        builder.append(ignore_dmg ? ChatColor.GREEN : ChatColor.RED);
        builder.append("IgnDmg");
        builder.append(ChatColor.GRAY);
        builder.append(", ");
        builder.append(ignore_nbt ? ChatColor.GREEN : ChatColor.RED);
        builder.append("IgnNBT");
        builder.append(ChatColor.GRAY);
        return builder.append("]}").toString();
    }

    @Override
    public ItemIdentifierStack getDisplayItem() {
        return stack;
    }

    public DictResource loadFromBitSet(BitSet bits) {
        use_od = bits.get(0);
        ignore_dmg = bits.get(1);
        ignore_nbt = bits.get(2);
        use_category = bits.get(3);
        return this;
    }

    public BitSet getBitSet() {
        BitSet bits = new BitSet();
        bits.set(0, use_od);
        bits.set(1, ignore_dmg);
        bits.set(2, ignore_nbt);
        bits.set(3, use_category);
        return bits;
    }

    public Identifier getIdentifier() {
        return new Identifier();
    }

    public class Identifier {

        private ItemIdentifier getItem() {
            return stack.getItem();
        }

        private BitSet getBitSet() {
            return DictResource.this.getBitSet();
        }

        private String getOreName() {
            return ore_name;
        }

        @Override
        public int hashCode() {
            return Objects.hashCode(getItem(), getBitSet(), getOreName());
        }

        @Override
        public boolean equals(Object obj) {
            if (obj instanceof Identifier id) {
                return id.getItem().equals(getItem()) && id.getBitSet().equals(getBitSet())
                        && Objects.equal(id.getOreName(), getOreName());
            }
            return false;
        }
    }
}
