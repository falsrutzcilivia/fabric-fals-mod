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

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

public class AimHelperClient implements ClientModInitializer {

    private static KeyBinding toggleKey;
    private static KeyBinding openConfigKey;
    private static KeyBinding toggleMaceBlockKey;

    private static volatile float lastSetYaw = Float.NaN;
    private static volatile float lastSetPitch = Float.NaN;
    private static volatile float currentTickProgress = 0.0f;

    // Mace Shield tracking state
    private static final Map<UUID, Double> playerPeakY = new HashMap<>();
    private static final Map<UUID, Double> playerLastY = new HashMap<>();
    private static volatile PlayerEntity activeMaceThreat = null;
    private static boolean isAutoBlockingMace = false;
    private static int previousHotbarSlot = -1;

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

        toggleMaceBlockKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aimhelper.maceblock",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                KeyBinding.Category.MISC
        ));

        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            currentTickProgress = 0.0f;
        });

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            AimConfig cfg = AimConfig.INSTANCE;

            if (cfg.activationMode == AimConfig.ActivationMode.TOGGLE) {
                while (toggleKey.wasPressed()) {
                    cfg.enabled = !cfg.enabled;
                    AimConfig.save();
                    if (client.player != null) {
                        client.player.sendMessage(
                                Text.literal("§7[Aim Assist] " + (cfg.enabled ? "§aON" : "§cOFF")),
                                true
                        );
                    }
                }
            } else {
                while (toggleKey.wasPressed()) {
                }
            }

            while (toggleMaceBlockKey.wasPressed()) {
                cfg.autoMaceBlock = !cfg.autoMaceBlock;
                AimConfig.save();
                if (client.player != null) {
                    client.player.sendMessage(
                            Text.literal("§7[Mace Shield] " + (cfg.autoMaceBlock ? "§aON" : "§cOFF")),
                            true
                    );
                }
            }

            while (openConfigKey.wasPressed()) {
                if (client.currentScreen == null) {
                    client.setScreen(ModMenuIntegration.createConfigScreen(null));
                }
            }

            updateMaceShieldTick(client, cfg);
        });

        Thread aimThread = new Thread(() -> {
            long lastStepNanos = System.nanoTime();

            while (true) {
                AimConfig cfg = AimConfig.INSTANCE;
                int hz = MathHelper.clamp(cfg.refreshRate, 20, 3600);
                long intervalNanos = 1_000_000_000L / hz;

                long now = System.nanoTime();
                long elapsed = now - lastStepNanos;

                if (elapsed < intervalNanos) {
                    long sleepMillis = (intervalNanos - elapsed) / 1_000_000L;
                    try {
                        if (sleepMillis > 1) {
                            Thread.sleep(sleepMillis - 1);
                        } else {
                            Thread.onSpinWait();
                        }
                    } catch (InterruptedException ignored) {
                    }
                    continue;
                }

                double deltaSeconds = elapsed / 1_000_000_000.0;
                lastStepNanos = now;

                if (deltaSeconds > 0.25) {
                    resetLastAngles();
                    continue;
                }

                currentTickProgress = Math.min(1.0f, currentTickProgress + (float) (deltaSeconds * 20.0));

                MinecraftClient client = MinecraftClient.getInstance();
                if (client == null || client.player == null || client.world == null || client.currentScreen != null) {
                    resetLastAngles();
                    continue;
                }

                PlayerEntity maceThreat = activeMaceThreat;
                if (cfg.autoMaceBlock && isAutoBlockingMace && maceThreat != null && maceThreat.isAlive()) {
                    try {
                        aimAtMaceThreat(client.player, maceThreat, deltaSeconds, currentTickProgress);
                    } catch (Exception ignored) {
                    }
                    continue;
                }

                boolean active = (cfg.activationMode == AimConfig.ActivationMode.TOGGLE)
                        ? cfg.enabled
                        : toggleKey.isPressed();

                if (!active) {
                    resetLastAngles();
                    continue;
                }

                boolean isElytraSpearActive = cfg.elytraSpear && isElytraSpearState(client.player);

                if (!isElytraSpearActive && !shouldAim(client, cfg)) {
                    resetLastAngles();
                    continue;
                }

                try {
                    processAim(client, cfg, deltaSeconds, currentTickProgress, isElytraSpearActive);
                } catch (Exception ignored) {
                }
            }
        }, "AimHelper-RefreshThread");
        aimThread.setDaemon(true);
        aimThread.start();
    }

    private static void updateMaceShieldTick(MinecraftClient client, AimConfig cfg) {
        if (client.player == null || client.world == null || !cfg.autoMaceBlock) {
            releaseMaceShield(client, cfg);
            activeMaceThreat = null;
            if (client.world == null) {
                playerPeakY.clear();
                playerLastY.clear();
            }
            return;
        }

        ClientPlayerEntity self = client.player;
        PlayerEntity foundThreat = null;
        double closestThreatDist = Double.MAX_VALUE;

        for (PlayerEntity other : client.world.getPlayers()) {
            if (other == self || !other.isAlive() || other.isCreative() || other.isSpectator()) {
                continue;
            }

            UUID id = other.getUuid();
            double currY = other.getY();
            double prevY = playerLastY.getOrDefault(id, currY);
            double peakY = playerPeakY.getOrDefault(id, currY);

            double dy = currY - prevY;
            if (other.isOnGround() || other.isGliding() || other.isTouchingWater() || other.isInLava() || dy > 0.01) {
                peakY = currY;
            } else if (currY > peakY) {
                peakY = currY;
            }

            playerPeakY.put(id, peakY);
            playerLastY.put(id, currY);

            double estimatedFallDistance = peakY - currY;

            if (!other.getMainHandStack().isOf(Items.MACE)) continue;
            if (estimatedFallDistance <= 1.5) continue;

            double heightAbove = currY - self.getY();
            if (heightAbove < 1.2) continue;

            double horizDist = Math.hypot(other.getX() - self.getX(), other.getZ() - self.getZ());
            double totalDist = self.distanceTo(other);

            if (totalDist > cfg.maceDetectRange || horizDist > 5.5) continue;

            double fallSpeedPerTick = Math.max(0.35, -dy);
            double ticksToImpact = heightAbove / fallSpeedPerTick;

            if (ticksToImpact <= cfg.maceImpactTicks && totalDist < closestThreatDist) {
                closestThreatDist = totalDist;
                foundThreat = other;
            }
        }

        Iterator<UUID> it = playerPeakY.keySet().iterator();
        while (it.hasNext()) {
            UUID id = it.next();
            if (client.world.getPlayerByUuid(id) == null) {
                it.remove();
                playerLastY.remove(id);
            }
        }

        // Only raise shield if we CANNOT dodge (trapped in slow motion OR stuck in mid-air)
        if (foundThreat != null && !isUnableToDodge(self)) {
            foundThreat = null;
        }

        activeMaceThreat = foundThreat;

        if (foundThreat != null) {
            if (!equipAndRaiseShield(client, self)) {
                releaseMaceShield(client, cfg);
            }
        } else {
            releaseMaceShield(client, cfg);
        }
    }

    private static boolean isUnableToDodge(ClientPlayerEntity self) {
        if (self.isGliding()) {
            return false;
        }

        Vec3d vel = self.getVelocity();
        double horizSpeed = Math.hypot(vel.x, vel.z);

        boolean inMidAir = !self.isOnGround();
        boolean tooSlowToDodge = horizSpeed < 0.14;

        return inMidAir || tooSlowToDodge;
    }

    private static boolean isShieldReady(ClientPlayerEntity player, ItemStack stack) {
        return !stack.isEmpty()
                && stack.isOf(Items.SHIELD)
                && !player.getItemCooldownManager().isCoolingDown(stack);
    }

    private static boolean equipAndRaiseShield(MinecraftClient client, ClientPlayerEntity player) {
        if (isShieldReady(player, player.getOffHandStack())) {
            client.options.useKey.setPressed(true);
            isAutoBlockingMace = true;
            return true;
        }

        if (isShieldReady(player, player.getMainHandStack())) {
            client.options.useKey.setPressed(true);
            isAutoBlockingMace = true;
            return true;
        }

        for (int slot = 0; slot < 9; slot++) {
            ItemStack stack = player.getInventory().getStack(slot);
            if (isShieldReady(player, stack)) {
                if (!isAutoBlockingMace) {
                    previousHotbarSlot = player.getInventory().getSelectedSlot();
                }
                player.getInventory().setSelectedSlot(slot);
                client.options.useKey.setPressed(true);
                isAutoBlockingMace = true;
                return true;
            }
        }

        return false;
    }

    private static void releaseMaceShield(MinecraftClient client, AimConfig cfg) {
        if (!isAutoBlockingMace) return;

        if (client != null && client.options != null) {
            client.options.useKey.setPressed(false);
        }

        if (cfg.maceSwapBack && previousHotbarSlot >= 0 && previousHotbarSlot < 9 && client != null && client.player != null) {
            client.player.getInventory().setSelectedSlot(previousHotbarSlot);
        }

        previousHotbarSlot = -1;
        isAutoBlockingMace = false;
    }

    private static void aimAtMaceThreat(ClientPlayerEntity player, PlayerEntity target, double deltaSeconds, float tickDelta) {
        Vec3d playerLerpedPos = player.getLerpedPos(tickDelta);
        Vec3d eyePos = new Vec3d(
                playerLerpedPos.x,
                playerLerpedPos.y + player.getStandingEyeHeight(),
                playerLerpedPos.z
        );

        Vec3d targetLerpedPos = target.getLerpedPos(tickDelta);
        Vec3d aimPoint = new Vec3d(
                targetLerpedPos.x,
                targetLerpedPos.y + (target.getHeight() * 0.45),
                targetLerpedPos.z
        );

        double diffX = aimPoint.x - eyePos.x;
        double diffY = aimPoint.y - eyePos.y;
        double diffZ = aimPoint.z - eyePos.z;
        double distXZ = Math.sqrt(diffX * diffX + diffZ * diffZ);

        float targetYaw = (float) (MathHelper.atan2(diffZ, diffX) * (180.0 / Math.PI)) - 90.0F;
        float targetPitch = (float) (-(MathHelper.atan2(diffY, distXZ) * (180.0 / Math.PI)));

        float currentYaw = player.getYaw();
        float currentPitch = player.getPitch();

        float deltaYaw = MathHelper.wrapDegrees(targetYaw - currentYaw);
        float deltaPitch = MathHelper.clamp(targetPitch, -90.0F, 90.0F) - currentPitch;

        float blockTurnSpeed = Math.max(1440.0f, AimConfig.INSTANCE.speed);
        float maxStep = (float) (blockTurnSpeed * deltaSeconds);
        float totalAngleDiff = (float) Math.hypot(deltaYaw, deltaPitch);

        if (totalAngleDiff > 0.001f) {
            float scale = Math.min(1.0f, maxStep / totalAngleDiff);
            float nextYaw = currentYaw + deltaYaw * scale;
            float nextPitch = MathHelper.clamp(currentPitch + deltaPitch * scale, -90.0F, 90.0F);
            player.setYaw(nextYaw);
            player.setPitch(nextPitch);
            lastSetYaw = nextYaw;
            lastSetPitch = nextPitch;
        }
    }

    private static void resetLastAngles() {
        lastSetYaw = Float.NaN;
        lastSetPitch = Float.NaN;
    }

    private static boolean isSpearItem(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (stack.isOf(Items.TRIDENT)) return true;
        String path = Registries.ITEM.getId(stack.getItem()).getPath();
        return path.contains("spear");
    }

    private static boolean isElytraSpearState(ClientPlayerEntity player) {
        if (!player.isGliding()) return false;
        return isSpearItem(player.getMainHandStack()) || isSpearItem(player.getOffHandStack());
    }

    private boolean shouldAim(MinecraftClient client, AimConfig cfg) {
        ClientPlayerEntity player = client.player;

        if (cfg.mode == AimConfig.PrimaryMode.AD) {
            boolean left = client.options.leftKey.isPressed();
            boolean right = client.options.rightKey.isPressed();
            if (!left && !right) {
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
        if (stack.isOf(Items.SHIELD)) {
            return true;
        }
        return isSpearItem(stack);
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

    private void processAim(MinecraftClient client, AimConfig cfg, double deltaSeconds, float tickDelta, boolean isElytraSpearActive) {
        double maxDist = isElytraSpearActive ? 16.0 : cfg.distance;
        double minDist = isElytraSpearActive ? 0.0 : cfg.minDistance;

        if (cfg.fov == 0 || maxDist <= 0.0 || maxDist < minDist) {
            resetLastAngles();
            return;
        }

        ClientPlayerEntity player = client.player;
        float currentYaw = player.getYaw();
        float currentPitch = player.getPitch();

        Vec3d playerLerpedPos = player.getLerpedPos(tickDelta);
        Vec3d eyePos = new Vec3d(
                playerLerpedPos.x,
                playerLerpedPos.y + player.getStandingEyeHeight(),
                playerLerpedPos.z
        );

        float yawRad = (float) Math.toRadians(currentYaw);
        float pitchRad = (float) Math.toRadians(currentPitch);
        Vec3d lookVec = new Vec3d(
                -Math.sin(yawRad) * Math.cos(pitchRad),
                -Math.sin(pitchRad),
                Math.cos(yawRad) * Math.cos(pitchRad)
        ).normalize();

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
            if (dist < minDist || dist > maxDist) {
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

        float userYawMove = Float.isNaN(lastSetYaw) ? 0.0f : Math.abs(MathHelper.wrapDegrees(currentYaw - lastSetYaw));
        float userPitchMove = Float.isNaN(lastSetPitch) ? 0.0f : Math.abs(currentPitch - lastSetPitch);
        float userInputMagnitude = (float) Math.hypot(userYawMove, userPitchMove);

        float resistanceFactor = 1.0f;
        if (cfg.mouseResistance < 100 && userInputMagnitude > 0.02f) {
            float userActivity = MathHelper.clamp(userInputMagnitude / 1.5f, 0.0f, 1.0f);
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

        float maxStep = (float) (cfg.speed * deltaSeconds * resistanceFactor);
        float totalAngleDiff = (float) Math.hypot(deltaYaw, deltaPitch);

        if (totalAngleDiff > 0.0005f) {
            float scale = Math.min(1.0f, maxStep / totalAngleDiff);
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
