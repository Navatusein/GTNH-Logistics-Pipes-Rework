package logisticspipes.commands.commands;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import net.minecraft.command.ICommandSender;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.EntityPlayerMP;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ChatComponentText;

import logisticspipes.commands.abstracts.ICommandHandler;
import logisticspipes.network.PacketGuards;
import logisticspipes.network.PacketHandler;
import logisticspipes.network.packets.debug.CraftingRequestDebugResponse;
import logisticspipes.proxy.MainProxy;
import logisticspipes.request.debug.CraftingRequestDebugManager;

/**
 * The crafting request debug recorder: write it to a file, open it in a window or clear it.
 * <p>
 * The file is written by the server, so it doesn't depend on sending the (large) snapshot over the network.
 */
public class CraftingDebugCommand implements ICommandHandler {

    private static final String FILE = "logs/lp-crafting-debug.txt";

    @Override
    public String[] getNames() {
        return new String[] { "craftdebug", "cd" };
    }

    @Override
    public boolean isCommandUsableBy(ICommandSender sender) {
        // the recorder holds every player's requests: operators, the host of a single player world and the console
        return !(sender instanceof EntityPlayer) || PacketGuards.isPrivileged((EntityPlayer) sender);
    }

    @Override
    public String[] getDescription() {
        return new String[] { "Crafting request debug: save (to " + FILE + "), open (window), clear" };
    }

    @Override
    public void executeCommand(ICommandSender sender, String[] args) {
        String action = args.length > 0 ? args[0].toLowerCase(java.util.Locale.ROOT) : "save";
        switch (action) {
            case "save" -> save(sender);
            case "open" -> open(sender);
            case "clear" -> {
                CraftingRequestDebugManager.clear();
                sender.addChatMessage(new ChatComponentText("Crafting debug log cleared."));
            }
            default -> sender.addChatMessage(new ChatComponentText("Usage: /lp craftdebug [save|open|clear]"));
        }
    }

    private static void save(ICommandSender sender) {
        File file = MinecraftServer.getServer().getFile(FILE);
        try {
            File dir = file.getParentFile();
            if (dir != null && !dir.isDirectory() && !dir.mkdirs()) {
                throw new IOException("cannot create " + dir);
            }
            Files.write(file.toPath(), CraftingRequestDebugManager.buildSnapshot().getBytes(StandardCharsets.UTF_8));
            sender.addChatMessage(new ChatComponentText("Crafting debug log saved to " + file.getAbsolutePath()));
        } catch (IOException e) {
            sender.addChatMessage(new ChatComponentText("Could not save the crafting debug log: " + e.getMessage()));
        }
    }

    private static void open(ICommandSender sender) {
        if (!(sender instanceof EntityPlayerMP player)) {
            sender.addChatMessage(new ChatComponentText("Only a player can open the window, use save instead."));
            return;
        }
        MainProxy.sendPacketToPlayer(
                PacketHandler.getPacket(CraftingRequestDebugResponse.class).setTitle("Crafting Request Debug")
                        .setPayload(CraftingRequestDebugManager.buildSnapshot()),
                player);
    }
}
