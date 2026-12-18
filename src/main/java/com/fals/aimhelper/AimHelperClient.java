package com.fals.aimhelper;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.mob.Monster;
import net.minecraft.entity.player.PlayerEntity;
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

    private static long lastFrameNanos = 0L;
    private static float lastSetYaw = Float.NaN;
    private static float lastSetPitch = Float.NaN;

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

            if (cfg.activationMode == AimConfig.ActivationMode.TOGGLE) {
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
            } else {
                while (toggleKey.wasPressed()) {
                }
            }

            while (openConfigKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(ModMenuIntegration.createConfigScreen(null));
                }
            }
        });

        HudRenderCallback.EVENT.register((drawContext, tickCounter) -> {
            long now = System.nanoTime();
            if (lastFrameNanos == 0L) {
                lastFrameNanos = now;
                return;
            }

            double deltaSeconds = (now - lastFrameNanos) / 1_000_000_000.0;
            lastFrameNanos = now;

            if (deltaSeconds <= 0.0 || deltaSeconds > 0.25) {
                resetLastAngles();
                return;
            }

            MinecraftClient client = MinecraftClient.getInstance();
            AimConfig cfg = AimConfig.INSTANCE;

            if (client.player == null || client.world == null || client.currentScreen != null) {
                resetLastAngles();
                return;
            }

            boolean active = (cfg.activationMode == AimConfig.ActivationMode.TOGGLE)
                    ? cfg.enabled
                    : toggleKey.isPressed();

            if (!active || !shouldAim(client, cfg)) {
                resetLastAngles();
                return;
            }

            float tickDelta = tickCounter.getTickProgress(true);
            processAim(client, cfg, deltaSeconds, tickDelta);
        });
    }

    private static void resetLastAngles() {
        lastSetYaw = Float.NaN;
        lastSetPitch = Float.NaN;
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

    private boolean isValidTarget(Entity entity, ClientPlayerEntity player, AimConfig cfg) {
        if (entity == null || entity == player || !entity.isAlive() || entity.isRemoved()) {
            return false;
        }

        if (entity instanceof PlayerEntity targetPlayer) {
            if (cfg.ignoreCreativeSpectator && (targetPlayer.isCreative() || targetPlayer.isSpectator())) {
                return false;
            }
            if (cfg.ignoreSleeping && targetPlayer.isSleeping()) {
                return false;
            }
            return true;
        }

        boolean isNonAI = !(entity instanceof LivingEntity) || (entity instanceof ArmorStandEntity);
        if (isNonAI) {
            if (cfg.ignoreNonAI) {
                return false;
            }
            return entity.canHit() || entity.getWidth() >= 0.4f;
        }

        LivingEntity living = (LivingEntity) entity;
        if (cfg.ignoreSleeping && living.isSleeping()) {
            return false;
        }

        boolean isHostile = (entity instanceof Monster)
                || (entity.getType().getSpawnGroup() == SpawnGroup.MONSTER);

        if (isHostile) {
            return !cfg.ignoreHostiles;
        } else {
            return !cfg.ignoreMobs;
        }
    }

    private void processAim(MinecraftClient client, AimConfig cfg, double deltaSeconds, float tickDelta) {
        if (cfg.fov == 0 || cfg.distance == 0.0) {
            resetLastAngles();
            return;
        }

        ClientPlayerEntity player = client.player;

        Vec3d playerLerpedPos = player.getLerpedPos(tickDelta);
        Vec3d eyePos = new Vec3d(
                playerLerpedPos.x,
                playerLerpedPos.y + player.getStandingEyeHeight(),
                playerLerpedPos.z
        );

        Vec3d lookVec = player.getRotationVec(tickDelta);
        Vec3d rayEnd = eyePos.add(lookVec.multiply(cfg.distance));

        double maxHalfAngle = cfg.fov / 2.0;

        Entity bestTarget = null;
        Vec3d bestPoint = null;
        double smallestAngle = maxHalfAngle + 0.001;

        for (Entity entity : client.world.getEntities()) {
            if (!isValidTarget(entity, player, cfg)) {
                continue;
            }

            Vec3d targetLerpedPos = entity.getLerpedPos(tickDelta);
            double halfWidth = entity.getWidth() / 2.0;
            double height = entity.getHeight();
            if (halfWidth <= 0.0 || height <= 0.0) continue;

            Box box = new Box(
                    targetLerpedPos.x - halfWidth,
                    targetLerpedPos.y,
                    targetLerpedPos.z - halfWidth,
                    targetLerpedPos.x + halfWidth,
                    targetLerpedPos.y + height,
                    targetLerpedPos.z + halfWidth
            );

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
                bestTarget = entity;
                bestPoint = closestPoint;
            }
        }

        if (bestTarget == null || bestPoint == null) {
            resetLastAngles();
            return;
        }

        Vec3d bestLerpedPos = bestTarget.getLerpedPos(tickDelta);
        double bestHalfW = bestTarget.getWidth() / 2.0;
        Box bestBox = new Box(
                bestLerpedPos.x - bestHalfW,
                bestLerpedPos.y,
                bestLerpedPos.z - bestHalfW,
                bestLerpedPos.x + bestHalfW,
                bestLerpedPos.y + bestTarget.getHeight(),
                bestLerpedPos.z + bestHalfW
        );

        if (bestBox.raycast(eyePos, rayEnd).isPresent()) {
            resetLastAngles();
            return;
        }

        float currentYaw = player.getYaw();
        float currentPitch = player.getPitch();

        float userYawMove = Float.isNaN(lastSetYaw) ? 0.0f : Math.abs(MathHelper.wrapDegrees(currentYaw - lastSetYaw));
        float userPitchMove = Float.isNaN(lastSetPitch) ? 0.0f : Math.abs(currentPitch - lastSetPitch);
        float userInputMagnitude = (float) Math.hypot(userYawMove, userPitchMove);

        float resistanceFactor = 1.0f;
        if (cfg.mouseResistance < 100 && userInputMagnitude > 0.05f) {
            float userActivity = MathHelper.clamp(userInputMagnitude / 2.5f, 0.0f, 1.0f);
            float resistRatio = cfg.mouseResistance / 100.0f;
            resistanceFactor = MathHelper.lerp(userActivity, 1.0f, resistRatio);
        }

        if (resistanceFactor <= 0.001f) {
            lastSetYaw = currentYaw;
            lastSetPitch = currentPitch;
            return;
        }

        double diffX = bestPoint.x - eyePos.x;
        double diffY = bestPoint.y - eyePos.y;
        double diffZ = bestPoint.z - eyePos.z;
        double distXZ = Math.sqrt(diffX * diffX + diffZ * diffZ);

        float targetYaw = (float) (MathHelper.atan2(diffZ, diffX) * (180.0 / Math.PI)) - 90.0F;
        float targetPitch = (float) (-(MathHelper.atan2(diffY, distXZ) * (180.0 / Math.PI)));

        float deltaYaw = MathHelper.wrapDegrees(targetYaw - currentYaw);
        float deltaPitch = MathHelper.clamp(targetPitch, -90.0F, 90.0F) - currentPitch;

        float maxStepThisFrame = (float) (cfg.speed * deltaSeconds * resistanceFactor);
        float totalAngleDiff = (float) Math.hypot(deltaYaw, deltaPitch);

        if (totalAngleDiff > 0.001f) {
            float scale = Math.min(1.0f, maxStepThisFrame / totalAngleDiff);
            float nextYaw = currentYaw + deltaYaw * scale;
            float nextPitch = MathHelper.clamp(currentPitch + deltaPitch * scale, -90.0F, 90.0F);

            player.setYaw(nextYaw);
            player.setPitch(nextPitch);

            lastSetYaw = nextYaw;
            lastSetPitch = nextPitch;
        } else {
            lastSetYaw = currentYaw;
            lastSetPitch = currentPitch;
        }
    }
}
