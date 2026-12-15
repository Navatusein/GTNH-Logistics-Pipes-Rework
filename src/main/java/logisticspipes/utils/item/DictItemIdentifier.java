package logisticspipes.utils.item;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraftforge.oredict.OreDictionary;

public class DictItemIdentifier {

    private static final ConcurrentHashMap<BitSet, DictItemIdentifier> identifiers = new ConcurrentHashMap<>();

    public static DictItemIdentifier getDictItemIdentifier(ItemIdentifier itemIdent) {
        BitSet ids = new BitSet();
        boolean hasDict = false;
        for (int id : OreDictionary.getOreIDs(itemIdent.unsafeMakeNormalStack(1))) {
            ids.set(id);
            hasDict = true;
        }
        if (!hasDict) {
            return null;
        }
        DictItemIdentifier dictIdent = DictItemIdentifier.identifiers.get(ids);
        if (dictIdent == null) {
            dictIdent = new DictItemIdentifier(ids);
            DictItemIdentifier.identifiers.put(ids, dictIdent);
        }
        return dictIdent;
    }

    private final List<DictIdentifier> parts = new ArrayList<>();

    private DictItemIdentifier(BitSet set) {
        int id = -1;
        while ((id = set.nextSetBit(id + 1)) != -1) {
            parts.add(DictIdentifier.getForId(id));
        }
    }

    /**
     * @return whether one of the ore dictionary names of the item is that name
     */
    public boolean hasName(String name) {
        for (DictIdentifier ident : parts) {
            if (ident.getName().equals(name)) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return the ore dictionary names of the item, in ore id order
     */
    public List<String> getNames() {
        List<String> names = new ArrayList<>(parts.size());
        for (DictIdentifier ident : parts) {
            names.add(ident.getName());
        }
        return names;
    }

    public boolean canMatch(DictItemIdentifier ident, boolean byName, boolean byCategory) {
        for (DictIdentifier ident1 : parts) {
            for (DictIdentifier ident2 : ident.parts) {
                if (ident1 == ident2) {
                    return true;
                }
                if (byName && ident1.canNameMatch(ident2)) {
                    return true;
                }
                if (byCategory && ident1.canCategoryMatch(ident2)) {
                    return true;
                }
            }
        }
        return false;
    }

    public void debugDumpData(boolean isClient) {
        StringBuilder builder = new StringBuilder("DictIdentifiers: [");
        boolean first = true;
        for (DictIdentifier ident : parts) {
            if (!first) {
                builder.append(", ");
            }
            ident.debugDumpData(isClient, builder);
            first = false;
        }
        builder.append("]");
        System.out.println(builder);
    }
}
