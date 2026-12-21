package logisticspipes.proxy.gtnh;

import net.minecraft.tileentity.TileEntity;

import cpw.mods.fml.common.Loader;
import gregtech.api.interfaces.tileentity.IGregTechTileEntity;
import gregtech.api.metatileentity.implementations.MTEBasicMachine;

/**
 * Questions about GregTech tiles. Callers go through {@link #isBasicMachine} only, which touches the GregTech classes
 * just when GregTech is installed.
 */
public final class GTMachines {

    private static final boolean GREGTECH = Loader.isModLoaded("gregtech");

    private GTMachines() {}

    /**
     * @return whether the tile is a single block GregTech processing machine, which lets items and fluids out of its
     *         output slots and tank only
     */
    public static boolean isBasicMachine(TileEntity tile) {
        return GREGTECH && Check.isBasicMachine(tile);
    }

    private static final class Check {

        static boolean isBasicMachine(TileEntity tile) {
            return tile instanceof IGregTechTileEntity gtTile && gtTile.getMetaTileEntity() instanceof MTEBasicMachine;
        }
    }
}
