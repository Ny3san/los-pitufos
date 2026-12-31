package net.fabricmc.fabric.api.client.rendering.v1.world;

import com.mojang.blaze3d.vertex.PoseStack;

public record WorldRenderContext(PoseStack matrices) {}
