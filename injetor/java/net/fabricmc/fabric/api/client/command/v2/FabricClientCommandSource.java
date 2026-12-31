package net.fabricmc.fabric.api.client.command.v2;

import net.minecraft.commands.SharedSuggestionProvider;

/** Only a type for the command tree: the real source is the game's own ClientSuggestionProvider, so never call getSource() with it. */
public interface FabricClientCommandSource extends SharedSuggestionProvider {}
