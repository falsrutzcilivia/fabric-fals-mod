package com.fals.aimhelper;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.lwjgl.glfw.GLFW;

public class AimHelperClient implements ClientModInitializer {

    private static KeyBinding toggleKey;
    private static KeyBinding openConfigKey;

    @Override
    public void onInitializeClient() {
        AimConfig.load();

        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aimhelper.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_R,
                KeyBinding.Category.MISC
        ));

        openConfigKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aimhelper.config",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyBinding.Category.MISC
        ));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            AimConfig cfg = AimConfig.INSTANCE;

            while (toggleKey.wasPressed()) {
                cfg.enabled = !cfg.enabled;
                AimConfig.save();
                if (client.player != null) {
                    client.player.sendMessage(
                            Text.literal("§7[AimHelper] " + (cfg.enabled ? "§aON" : "§cOFF")),
                            true
                    );
                }
            }

            while (openConfigKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(ModMenuIntegration.createConfigScreen(null));
                }
            }

            if (!cfg.enabled || client.player == null || client.world == null || client.currentScreen != null) {
                return;
            }

            if (!shouldAim(client, cfg)) {
                return;
            }

            processAim(client, cfg);
        });
    }

    private boolean shouldAim(MinecraftClient client, AimConfig cfg) {
        ClientPlayerEntity player = client.player;

        if (cfg.mode == AimConfig.PrimaryMode.WS) {
            boolean forward = client.options.forwardKey.isPressed();
            boolean back = client.options.backKey.isPressed();
            if (!forward && !back) {
                return false;
            }
        }

        if (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE) {
            boolean pressingMoveKey = client.options.forwardKey.isPressed()
                    || client.options.backKey.isPressed()
                    || client.options.leftKey.isPressed()
                    || client.options.rightKey.isPressed()
                    || client.options.jumpKey.isPressed();

            Vec3d vel = player.getVelocity();
            boolean hasVelocity = Math.hypot(vel.x, vel.z) > 0.005 || Math.abs(vel.y + 0.0784) > 0.01;

            if (!pressingMoveKey && !hasVelocity) {
                return false;
            }
        }

        if (cfg.stopWhenUse) {
            if (player.isGliding()) {
                return false;
            }

            if (player.isUsingItem()) {
                ItemStack activeStack = player.getActiveItem();
                if (!isAllowedUseItem(activeStack)) {
                    return false;
                }
            }
        }

        return true;
    }

    private boolean isAllowedUseItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.isOf(Items.SHIELD) || stack.isOf(Items.TRIDENT)) {
            return true;
        }
        String itemPath = Registries.ITEM.getId(stack.getItem()).getPath();
        return itemPath.contains("spear");
    }

    private void processAim(MinecraftClient client, AimConfig cfg) {
        if (cfg.fov == 0 || cfg.distance == 0.0) return;

        ClientPlayerEntity player = client.player;
        Vec3d eyePos = player.getEyePos();
        Vec3d lookVec = player.getRotationVec(1.0F);
        Vec3d rayEnd = eyePos.add(lookVec.multiply(cfg.distance));

        LivingEntity bestTarget = null;
        Vec3d bestPoint = null;
        double smallestAngle = cfg.fov;

        for (Entity entity : client.world.getEntities()) {
            if (!(entity instanceof LivingEntity living) || entity == player || !living.isAlive()) {
                continue;
            }

            Box box = living.getBoundingBox();
            double clampedX = MathHelper.clamp(eyePos.x, box.minX, box.maxX);
            double clampedY = MathHelper.clamp(eyePos.y, box.minY, box.maxY);
            double clampedZ = MathHelper.clamp(eyePos.z, box.minZ, box.maxZ);
            Vec3d closestPoint = new Vec3d(clampedX, clampedY, clampedZ);

            double dist = eyePos.distanceTo(closestPoint);
            if (dist > cfg.distance) {
                continue;
            }

            Vec3d dirToTarget = closestPoint.subtract(eyePos).normalize();
            double dot = MathHelper.clamp(lookVec.dotProduct(dirToTarget), -1.0, 1.0);
            double angle = Math.toDegrees(Math.acos(dot));

            if (angle <= smallestAngle) {
                smallestAngle = angle;
                bestTarget = living;
                bestPoint = closestPoint;
            }
        }

        if (bestTarget == null || bestPoint == null) return;

        if (bestTarget.getBoundingBox().raycast(eyePos, rayEnd).isPresent()) {
            return;
        }

        double diffX = bestPoint.x - eyePos.x;
        double diffY = bestPoint.y - eyePos.y;
        double diffZ = bestPoint.z - eyePos.z;
        double distXZ = Math.sqrt(diffX * diffX + diffZ * diffZ);

        float targetYaw = (float) (MathHelper.atan2(diffZ, diffX) * (180.0 / Math.PI)) - 90.0F;
        float targetPitch = (float) (-(MathHelper.atan2(diffY, distXZ) * (180.0 / Math.PI)));

        float currentYaw = player.getYaw();
        float currentPitch = player.getPitch();

        float deltaYaw = MathHelper.wrapDegrees(targetYaw - currentYaw);
        float deltaPitch = MathHelper.clamp(targetPitch, -90.0F, 90.0F) - currentPitch;

        float maxStepPerTick = cfg.speed / 20.0f;
        float totalAngleDiff = (float) Math.hypot(deltaYaw, deltaPitch);

        if (totalAngleDiff > 0.001f) {
            float scale = Math.min(1.0f, maxStepPerTick / totalAngleDiff);
            player.setYaw(currentYaw + deltaYaw * scale);
            player.setPitch(MathHelper.clamp(currentPitch + deltaPitch * scale, -90.0F, 90.0F));
        }
    }
}
