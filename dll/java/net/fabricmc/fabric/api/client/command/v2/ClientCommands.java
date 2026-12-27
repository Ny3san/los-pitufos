package net.fabricmc.fabric.api.client.command.v2;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.tree.CommandNode;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import org.slf4j.LoggerFactory;

/** Commands that run on the client: tried before the server's, and added to its tree for the suggestions. */
public final class ClientCommands {
    private static CommandDispatcher<Object> active = new CommandDispatcher<>();

    public static LiteralArgumentBuilder<FabricClientCommandSource> literal(String name) { return LiteralArgumentBuilder.literal(name); }

    public static <T> RequiredArgumentBuilder<FabricClientCommandSource, T> argument(String name, ArgumentType<T> type) {
        return RequiredArgumentBuilder.argument(name, type);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void rebuild(ClientPacketListener connection) {
        active = new CommandDispatcher<>();
        ClientCommandRegistrationCallback.EVENT.invoker().register((CommandDispatcher) active,
            CommandBuildContext.simple(connection.registryAccess(), connection.enabledFeatures()));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void addTo(ClientPacketListener connection) {
        copy(active.getRoot(), (CommandNode) connection.getCommands().getRoot());
    }

    /** The copies only complete the text; running goes through {@link #execute}. */
    private static void copy(CommandNode<Object> from, CommandNode<Object> to) {
        for (CommandNode<Object> child : from.getChildren()) {
            ArgumentBuilder<Object, ?> builder = child.createBuilder();
            if (builder.getCommand() != null) builder.executes(c -> 0);
            CommandNode<Object> node = builder.build();
            to.addChild(node);
            copy(child, node);
        }
    }

    /** False when the command is not one of ours, so it goes on to the server. */
    public static boolean execute(ClientPacketListener connection, String command) {
        if (active.getRoot().getChild(command.split(" ", 2)[0]) == null) return false;
        try {
            active.execute(command, connection.getSuggestionsProvider());
        } catch (CommandSyntaxException e) {
            var builtIn = CommandSyntaxException.BUILT_IN_EXCEPTIONS;
            if (e.getType() == builtIn.dispatcherUnknownCommand() || e.getType() == builtIn.dispatcherParseException()) return false; // the server may have more of it
            Component message = ComponentUtils.fromMessage(e.getRawMessage());
            error(e.getContext() == null ? message : Component.translatable("command.context.parse_error", message, e.getCursor(), e.getContext()));
        } catch (Exception e) {
            LoggerFactory.getLogger(ClientCommands.class).warn("Client command failed: {}", command, e);
            error(Component.literal(String.valueOf(e.getMessage())));
        }
        return true;
    }

    private static void error(Component message) {
        Minecraft.getInstance().gui.hud.getChat().addClientSystemMessage(Component.empty().append(message).withStyle(ChatFormatting.RED));
    }

    private ClientCommands() {}
}
