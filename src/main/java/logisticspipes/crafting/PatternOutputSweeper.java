package logisticspipes.crafting;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

import net.minecraft.inventory.IInventory;
import net.minecraft.inventory.ISidedInventory;
import net.minecraft.item.ItemStack;
import net.minecraftforge.common.util.ForgeDirection;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.IFluidHandler;

import logisticspipes.interfaces.IInventoryUtil;
import logisticspipes.logisticspipes.IRoutedItem;
import logisticspipes.logisticspipes.IRoutedItem.TransportMode;
import logisticspipes.pipes.PipeItemsPatternCraftingLogistics;
import logisticspipes.pipes.basic.CoreRoutedPipe;
import logisticspipes.proxy.SimpleServiceLocator;
import logisticspipes.proxy.gtnh.GTMachines;
import logisticspipes.routing.order.LogisticsFluidOrder;
import logisticspipes.routing.order.LogisticsItemOrder;
import logisticspipes.utils.AdjacentTile;
import logisticspipes.utils.FluidIdentifier;
import logisticspipes.utils.SidedInventoryMinecraftAdapter;
import logisticspipes.utils.item.ItemIdentifier;
import logisticspipes.utils.tuples.Pair;

/**
 * Keeps the output of the crafting target free.
 * <p>
 * Orders take exactly what they asked for, so a chance output (the second wood pulp of a GregTech macerator), what a
 * cancelled craft left behind, or the surplus a later slice still counts on stays in the machine. A GT single block
 * machine puts the first output of every recipe into the same slot, so any of these blocks the other patterns of the
 * pipe from finishing there. This takes them out: what an order or a running request still wants goes to the pipe's
 * {@link PatternOutputHolding}, the rest goes to storage. Held outputs nobody wants any more go to storage too.
 * <p>
 * From a single block GregTech machine everything it lets out is taken: those give out of their output slots and tank
 * only. From any other target (a chest, an interface, a bus) only what the patterns of this pipe declare as output, so
 * nothing else stored there is touched. Fluids only go to a fluid sink that takes them; until one does they stay held,
 * so they never end up in an item storage as fluid containers.
 */
final class PatternOutputSweeper {

    private static final int INTERVAL_TICKS = 20;
    private static final int MOVES_PER_RUN = 4;

    private final ModulePatternCrafting module;
    private final PipeItemsPatternCraftingLogistics pipe;
    private final AdjacentInventoryHandler adjacentInventory;

    PatternOutputSweeper(ModulePatternCrafting module, PipeItemsPatternCraftingLogistics pipe,
            AdjacentInventoryHandler adjacentInventory) {
        this.module = module;
        this.pipe = pipe;
        this.adjacentInventory = adjacentInventory;
    }

    void tick() {
        if (!pipe.isNthTick(INTERVAL_TICKS)) {
            return;
        }
        int moves = MOVES_PER_RUN;
        AdjacentTile target = adjacentInventory.getConnected();
        if (target != null && !(target.tile instanceof PatternLogisticsCraftingTableTileEntity)) {
            boolean machine = GTMachines.isBasicMachine(target.tile);
            moves = sweepItems(target, machine, moves);
            moves = sweepFluid(target, machine, moves);
        }
        moves = flushHeldItems(moves);
        flushHeldFluids(moves);
    }

    private int sweepItems(AdjacentTile target, boolean machine, int moves) {
        if (!(target.tile instanceof IInventory inventory)) {
            return moves;
        }
        if (inventory instanceof ISidedInventory sided) {
            inventory = new SidedInventoryMinecraftAdapter(sided, target.orientation.getOpposite(), true);
        }
        IInventoryUtil util = SimpleServiceLocator.inventoryUtilFactory.getInventoryUtil(inventory, target.orientation);
        Set<ItemIdentifier> declared = module.getOutputItems();
        for (Map.Entry<ItemIdentifier, Integer> content : util.getItemsAndCount().entrySet()) {
            if (moves <= 0) {
                break;
            }
            ItemIdentifier item = content.getKey();
            if (content.getValue() <= 0 || item.isFluidContainer()) {
                continue;
            }
            if (!(machine || declared.contains(item) && !module.isPatternIngredient(item))) {
                continue;
            }
            boolean wanted = isWanted(item);
            if (!wanted && !hasStorageFor(item)) {
                continue;
            }
            int count = Math.min(content.getValue(), item.getMaxStackSize());
            if (!pipe.useEnergy(count)) {
                break;
            }
            ItemStack taken = util.getMultipleItems(item, count);
            if (taken == null || taken.stackSize <= 0) {
                continue;
            }
            adjacentInventory.invalidateContentCache();
            moves--;
            if (wanted) {
                module.getOutputHolding().addItem(item, taken.stackSize);
                module.markCraftingStateDirty();
                module.debugEvent("FLOW", "held wanted output item=%s amount=%d", item, taken.stackSize);
            } else {
                pipe.sendStack(taken, -1, CoreRoutedPipe.ItemSendMode.Normal, null);
                module.debugEvent("FLOW", "swept unordered item=%s amount=%d to storage", item, taken.stackSize);
            }
        }
        return moves;
    }

    private int sweepFluid(AdjacentTile target, boolean machine, int moves) {
        if (moves <= 0 || !(target.tile instanceof IFluidHandler handler)) {
            return moves;
        }
        ForgeDirection side = target.orientation.getOpposite();
        FluidStack available = handler.drain(side, Integer.MAX_VALUE, false);
        if (available == null || available.amount <= 0) {
            return moves;
        }
        FluidIdentifier fluid = FluidIdentifier.get(available);
        if (!(machine || declaresFluidOutput(fluid) && !module.isPatternIngredient(fluid.getItemIdentifier()))) {
            return moves;
        }
        boolean wanted = isWanted(fluid);
        int amount = available.amount;
        Pair<Integer, Integer> sink = null;
        if (!wanted) {
            sink = fluidSinkFor(available);
            if (sink == null) {
                return moves;
            }
            amount = Math.min(amount, sink.getValue2());
        }
        if (!pipe.useEnergy(Math.max(1, amount / 1000))) {
            return moves;
        }
        FluidStack taken = handler.drain(side, amount, true);
        if (taken == null || taken.amount <= 0) {
            return moves;
        }
        adjacentInventory.invalidateContentCache();
        if (wanted) {
            module.getOutputHolding().addFluid(fluid, taken.amount);
            module.markCraftingStateDirty();
            module.debugEvent("FLOW", "held wanted output fluid=%s amount=%d", fluid, taken.amount);
        } else {
            sendFluid(taken, sink.getValue1());
            module.debugEvent("FLOW", "swept unordered fluid=%s amount=%d to storage", fluid, taken.amount);
        }
        return moves - 1;
    }

    private int flushHeldItems(int moves) {
        PatternOutputHolding holding = module.getOutputHolding();
        for (ItemIdentifier item : new ArrayList<>(holding.items().keySet())) {
            if (moves <= 0) {
                break;
            }
            if (isWanted(item) || !hasStorageFor(item)) {
                continue;
            }
            int count = holding.takeItem(item, item.getMaxStackSize());
            if (count <= 0) {
                continue;
            }
            moves--;
            module.markCraftingStateDirty();
            pipe.sendStack(item.makeNormalStack(count), -1, CoreRoutedPipe.ItemSendMode.Normal, null);
            module.debugEvent("FLOW", "sent held item=%s amount=%d to storage", item, count);
        }
        return moves;
    }

    private void flushHeldFluids(int moves) {
        PatternOutputHolding holding = module.getOutputHolding();
        for (FluidIdentifier fluid : new ArrayList<>(holding.fluids().keySet())) {
            if (moves <= 0) {
                return;
            }
            if (isWanted(fluid)) {
                continue;
            }
            Pair<Integer, Integer> sink = fluidSinkFor(fluid.makeFluidStack(holding.fluids().get(fluid)));
            if (sink == null) {
                continue;
            }
            int amount = holding.takeFluid(fluid, sink.getValue2());
            if (amount <= 0) {
                continue;
            }
            moves--;
            module.markCraftingStateDirty();
            sendFluid(fluid.makeFluidStack(amount), sink.getValue1());
            module.debugEvent("FLOW", "sent held fluid=%s amount=%d to a fluid sink", fluid, amount);
        }
    }

    private boolean declaresFluidOutput(FluidIdentifier fluid) {
        for (ItemIdentifier output : module.getOutputItems()) {
            if (output.isFluidContainer() && fluid.equals(FluidIdentifier.get(output))) {
                return true;
            }
        }
        return false;
    }

    /**
     * @return whether an order of this pipe wants the item, or a running request will still ask this pipe for it: a
     *         later slice of a staged branch may be counted on the surplus an earlier slice left behind
     */
    private boolean isWanted(ItemIdentifier item) {
        for (LogisticsItemOrder order : pipe.getItemOrderManager()) {
            if (order.getResource().getItem().equals(item)) {
                return true;
            }
        }
        return isPromisedLater(item);
    }

    private boolean isWanted(FluidIdentifier fluid) {
        for (LogisticsFluidOrder order : pipe.getPatternFluidOrderManager()) {
            if (order.getFluid().equals(fluid)) {
                return true;
            }
        }
        return isPromisedLater(fluid.getItemIdentifier());
    }

    private boolean isPromisedLater(ItemIdentifier item) {
        for (PatternCraftingOrder order : PatternCraftingInstanceRegistry.liveOrders()) {
            if (order.branch.hasPendingPromise(module, item)) {
                return true;
            }
            for (PatternCraftingBranch branch : order.ingredientBranches) {
                if (branch.hasPendingPromise(module, item)) {
                    return true;
                }
            }
        }
        return false;
    }

    private boolean hasStorageFor(ItemIdentifier item) {
        int source = pipe.getRouterId();
        return SimpleServiceLocator.logisticsManager
                .hasDestination(item, true, source, Collections.singletonList(source)) != null;
    }

    /** @return the fluid sink's router and how much it takes, or null when no fluid sink takes any */
    private Pair<Integer, Integer> fluidSinkFor(FluidStack fluid) {
        Pair<Integer, Integer> reply = SimpleServiceLocator.logisticsFluidManager
                .getBestReply(fluid, pipe.getRouter(), Collections.singletonList(pipe.getRouterId()));
        if (reply == null || reply.getValue1() == null
                || reply.getValue1() == 0
                || reply.getValue2() == null
                || reply.getValue2() <= 0) {
            return null;
        }
        return reply;
    }

    /** Sends fluid to that fluid sink, addressed, so it can't end up in an item storage as a container. */
    private void sendFluid(FluidStack fluid, int sinkRouter) {
        IRoutedItem item = SimpleServiceLocator.routedItemHelper
                .createNewTravelItem(SimpleServiceLocator.logisticsFluidManager.getFluidContainer(fluid));
        item.setDestination(sinkRouter);
        item.setTransportMode(TransportMode.Passive);
        AdjacentTile connected = adjacentInventory.getConnected();
        pipe.queueRoutedItem(item, connected != null ? connected.orientation : ForgeDirection.UP);
    }
}
