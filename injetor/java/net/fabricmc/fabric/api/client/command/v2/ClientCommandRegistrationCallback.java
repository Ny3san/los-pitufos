package net.fabricmc.fabric.api.client.command.v2;

import com.mojang.brigadier.CommandDispatcher;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.commands.CommandBuildContext;

public interface ClientCommandRegistrationCallback {
    Event<ClientCommandRegistrationCallback> EVENT = new Event<>(all -> (dispatcher, context) -> {
        for (ClientCommandRegistrationCallback l : all) l.register(dispatcher, context);
    });

    void register(CommandDispatcher<FabricClientCommandSource> dispatcher, CommandBuildContext context);
}
