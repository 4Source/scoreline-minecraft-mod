package com.example.examplemod;

import net.minecraft.commands.Commands;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/**
 * Example Mod's entry point, which NeoForge creates at startup. It adds the command {@code /examplemod complete_quest}, with which anyone changes their own values by hand.
 * <p>
 * It names no class of Scoreline's API, so the mod also loads on a server without Scoreline. Only {@link ExampleStats} does, and only Scoreline asks for that one.
 */
@Mod("examplemod")
public final class ExampleMod {
    /** Adds the command, and empties the records when a server stops. */
    public ExampleMod() {
        NeoForge.EVENT_BUS.addListener(this::onServerStopped);
        NeoForge.EVENT_BUS.addListener(this::onCommand);
    }

    /**
     * Forgets every player when a server stops. In singleplayer the game runs on, so without this the next world would start with the values of the last one.
     *
     * @param event the server's stopped event on the game bus
     */
    private void onServerStopped(ServerStoppedEvent event) {
        PlayerRecords.CURRENT.clear();
    }

    /**
     * Adds {@code /examplemod complete_quest}, which counts a quest for the player who runs it. Run from the console it fails, as there is no player.
     *
     * @param event the event with the list of all commands, on the game bus
     */
    private void onCommand(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("examplemod").then(Commands.literal("complete_quest").executes(context -> {
            PlayerRecords.CURRENT.completeQuest(context.getSource().getPlayerOrException().getUUID());
            // Tells Minecraft that the command worked
            return 1;
        })));
    }
}
