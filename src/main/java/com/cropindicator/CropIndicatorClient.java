package com.cropindicator;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.CropBlock;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.util.InputUtil;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Property;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public class CropIndicatorClient implements ClientModInitializer {

    private static boolean enabled = true;
    private static KeyBinding toggleKey;
    private static final int SCAN_RADIUS = 16;

    @Override
    public void onInitializeClient() {
        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.cropindicator.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_H,
                "category.cropindicator"
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.wasPressed()) {
                enabled = !enabled;
                if (client.player != null) {
                    Text status = Text.literal("Crop Indicator: ")
                            .append(Text.literal(enabled ? "ON" : "OFF")
                                    .formatted(enabled ? Formatting.GREEN : Formatting.RED));
                    client.player.sendMessage(status, true);
                }
            }
        });

        WorldRenderEvents.AFTER_TRANSLUCENT.register(this::renderCropMarkers);
    }

    private void renderCropMarkers(WorldRenderContext context) {
        if (!enabled) return;

        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null) return;

        Camera camera = context.camera();
        Vec3d camPos = camera.getPos();
        MatrixStack matrices = context.matrixStack();
        VertexConsumerProvider consumers = context.consumers();
        if (matrices == null || consumers == null) return;

        BlockPos playerPos = client.player.getBlockPos();
        TextRenderer textRenderer = client.textRenderer;
        Text marker = Text.literal("!").formatted(Formatting.GREEN, Formatting.BOLD);
        float halfWidth = -textRenderer.getWidth(marker) / 2.0f;

        for (BlockPos pos : BlockPos.iterate(
                playerPos.add(-SCAN_RADIUS, -4, -SCAN_RADIUS),
                playerPos.add(SCAN_RADIUS, 4, SCAN_RADIUS))) {

            BlockState state = client.world.getBlockState(pos);
            if (!isMatureCrop(state)) continue;

            double x = pos.getX() + 0.5 - camPos.x;
            double y = pos.getY() + 1.15 - camPos.y;
            double z = pos.getZ() + 0.5 - camPos.z;

            matrices.push();
            matrices.translate(x, y, z);
            matrices.multiply(camera.getRotation());
            matrices.scale(0.03f, -0.03f, 0.03f);

            textRenderer.draw(
                    marker,
                    halfWidth,
                    0f,
                    0xFF55FF55,
                    true,
                    matrices.peek().getPositionMatrix(),
                    consumers,
                    TextRenderer.TextLayerType.SEE_THROUGH,
                    0,
                    0xF000F0
            );
            matrices.pop();
        }
    }

    private boolean isMatureCrop(BlockState state) {
        Block block = state.getBlock();

        // Covers all standard vanilla crops & subclasses
        if (block instanceof CropBlock crop) {
            return crop.isMature(state);
        }

        // Covers Croptopia crops (and tree crops) via namespace + age property
        Identifier id = Registries.BLOCK.getId(block);
        if ("croptopia".equals(id.getNamespace())) {
            for (Property<?> prop : state.getProperties()) {
                if (prop instanceof IntProperty intProp && "age".equals(intProp.getName())) {
                    int currentAge = state.get(intProp);
                    int maxAge = intProp.getValues().stream().mapToInt(Integer::intValue).max().orElse(-1);
                    return currentAge >= maxAge && maxAge > 0;
                }
            }
        }
        return false;
    }
}
