package logisticspipes.crafting.requesttable.upgrades;

import logisticspipes.crafting.requesttable.mk2.RequestTableMk2Pipe;
import logisticspipes.modules.abstractmodules.LogisticsModule;
import logisticspipes.pipes.basic.CoreRoutedPipe;
import logisticspipes.pipes.upgrades.IPipeUpgrade;

/**
 * Base implementation for upgrades that only apply to the request table Mk2.
 */
abstract class RequestTableStorageUpgrade implements IPipeUpgrade {

    @Override
    public boolean needsUpdate() {
        return true;
    }

    @Override
    public boolean isAllowedForPipe(CoreRoutedPipe pipe) {
        return pipe instanceof RequestTableMk2Pipe;
    }

    @Override
    public boolean isAllowedForModule(LogisticsModule module) {
        return false;
    }

    @Override
    public String[] getAllowedPipes() {
        return new String[] { "requestTableMk2" };
    }

    @Override
    public String[] getAllowedModules() {
        return new String[] {};
    }
}
