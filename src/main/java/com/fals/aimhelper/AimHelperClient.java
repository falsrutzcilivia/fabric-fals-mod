package com.fals.aimhelper;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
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
import net.minecraft.entity.decoration.MannequinEntity;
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
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.locks.LockSupport;

public class AimHelperClient implements ClientModInitializer {

    private static KeyBinding toggleKey;
    private static KeyBinding stopTimerKey;
    private static KeyBinding unlockTargetKey;
    private static KeyBinding maceToggleKey;
    private static KeyBinding openConfigKey;

    private static volatile boolean afkMode = false;
    private static volatile long timerEndMillis = 0L;
    private static volatile UUID lockedTargetUuid = null;
    private static volatile Entity cachedBestTarget = null;
    private static volatile boolean shouldAimNow = false;

    private static volatile float lastSetYaw = Float.NaN;
    private static volatile float lastSetPitch = Float.NaN;
    private static volatile long stillSinceMillis = 0L;

    private static final Map<UUID, Double> playerPeakY = new HashMap<>();
    private static volatile boolean blockingMace = false;
    private static int previousHotbarSlot = -1;

    public static void clearLockedTarget() {
        lockedTargetUuid = null;
        cachedBestTarget = null;
    }

    @Override
    public void onInitializeClient() {
        AimConfig.load();

        toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aimhelper.toggle",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_R,
                KeyBinding.Category.MISC
        ));

        stopTimerKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aimhelper.stoptimer",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_X,
                KeyBinding.Category.MISC
        ));

        unlockTargetKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aimhelper.unlock",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_C,
                KeyBinding.Category.MISC
        ));

        maceToggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aimhelper.maceblock",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_G,
                KeyBinding.Category.MISC
        ));

        openConfigKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
                "key.aimhelper.config",
                InputUtil.Type.KEYSYM,
                GLFW.GLFW_KEY_RIGHT_SHIFT,
                KeyBinding.Category.MISC
        ));

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(ClientCommandManager.literal("afktoggle")
                    .executes(context -> {
                        afkMode = !afkMode;
                        if (afkMode) {
                            shouldAimNow = false;
                            cachedBestTarget = null;
                            releaseMaceShield(MinecraftClient.getInstance(), AimConfig.INSTANCE);
                        }
                        context.getSource().sendFeedback(
                                Text.literal("§7[AimHelper] AFK Mode: " + (afkMode ? "§eON (Paused until you move)" : "§aOFF"))
                        );
                        return 1;
                    }));
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            AimConfig cfg = AimConfig.INSTANCE;

            if (cfg.activationMode == AimConfig.ActivationMode.TOGGLE) {
                while (toggleKey.wasPressed()) {
                    cfg.enabled = !cfg.enabled;
                    if (!cfg.enabled) clearLockedTarget();
                    AimConfig.save();
                    if (client.player != null) {
                        client.player.sendMessage(
                                Text.literal("§7[AimHelper] " + (cfg.enabled ? "§aON" : "§cOFF")),
                                true
                        );
                    }
                }
            } else if (cfg.activationMode == AimConfig.ActivationMode.TIMER) {
                while (toggleKey.wasPressed()) {
                    timerEndMillis = System.currentTimeMillis() + (cfg.timerSeconds * 1000L);
                    if (client.player != null) {
                        client.player.sendMessage(
                                Text.literal("§7[AimHelper] §eTimer Started (" + cfg.timerSeconds + "s)"),
                                true
                        );
                    }
                }
            } else {
                while (toggleKey.wasPressed()) {
                }
            }

            while (stopTimerKey.wasPressed()) {
                if (timerEndMillis != 0L) {
                    timerEndMillis = 0L;
                    clearLockedTarget();
                    if (client.player != null) {
                        client.player.sendMessage(Text.literal("§7[AimHelper] §cTimer Stopped"), true);
                    }
                }
            }

            while (unlockTargetKey.wasPressed()) {
                clearLockedTarget();
                if (client.player != null) {
                    client.player.sendMessage(Text.literal("§7[AimHelper] §bTarget Unlocked"), true);
                }
            }

            while (maceToggleKey.wasPressed()) {
                cfg.autoMaceBlock = !cfg.autoMaceBlock;
                AimConfig.save();
                if (!cfg.autoMaceBlock) {
                    releaseMaceShield(client, cfg);
                }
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

            if (client.player == null || client.world == null) {
                shouldAimNow = false;
                cachedBestTarget = null;
                releaseMaceShield(client, cfg);
                return;
            }

            if (afkMode) {
                boolean proactiveMove = client.options.forwardKey.isPressed()
                        || client.options.backKey.isPressed()
                        || client.options.leftKey.isPressed()
                        || client.options.rightKey.isPressed()
                        || client.options.jumpKey.isPressed()
                        || client.options.sneakKey.isPressed()
                        || client.options.attackKey.isPressed()
                        || client.options.useKey.isPressed();

                if (proactiveMove) {
                    afkMode = false;
                    client.player.sendMessage(Text.literal("§7[AimHelper] §aAFK Mode Auto-Disabled"), true);
                } else {
                    shouldAimNow = false;
                    cachedBestTarget = null;
                    releaseMaceShield(client, cfg);
                    return;
                }
            }

            if (cfg.autoMaceBlock) {
                updateMaceShield(client, cfg);
            } else {
                releaseMaceShield(client, cfg);
            }

            boolean active = switch (cfg.activationMode) {
                case TOGGLE -> cfg.enabled;
                case HOLD -> toggleKey.isPressed();
                case TIMER -> {
                    if (timerEndMillis != 0L && Long.compare(System.currentTimeMillis(), timerEndMillis) == -1) {
                        yield true;
                    } else {
                        if (timerEndMillis != 0L) {
                            timerEndMillis = 0L;
                            clearLockedTarget();
                        }
                        yield false;
                    }
                }
            };

            if (!active || blockingMace || client.currentScreen != null || !shouldAim(client, cfg)) {
                shouldAimNow = false;
                cachedBestTarget = null;
                resetLastAngles();
                return;
            }

            boolean isPlayerMoving = client.options.forwardKey.isPressed()
                    || client.options.backKey.isPressed()
                    || client.options.leftKey.isPressed()
                    || client.options.rightKey.isPressed()
                    || client.options.jumpKey.isPressed()
                    || Double.compare(Math.hypot(client.player.getVelocity().x, client.player.getVelocity().z), 0.005) == 1
                    || Double.compare(Math.abs(client.player.getVelocity().y + 0.0784), 0.01) == 1;

            if (isPlayerMoving) {
                stillSinceMillis = 0L;
            } else if (stillSinceMillis == 0L) {
                stillSinceMillis = System.currentTimeMillis();
            }

            cachedBestTarget = findBestTarget(client, cfg);
            shouldAimNow = (cachedBestTarget != null);
        });

        Thread aimThread = new Thread(() -> {
            long lastNanos = System.nanoTime();
            while (true) {
                AimConfig cfg = AimConfig.INSTANCE;
                int hz = MathHelper.clamp(cfg.refreshRate, 20, 3600);
                long intervalNanos = 1_000_000_000L / hz;

                long now = System.nanoTime();
                long elapsed = now - lastNanos;
                if (Long.compare(elapsed, intervalNanos) == -1) {
                    LockSupport.parkNanos(intervalNanos - elapsed);
                    continue;
                }

                double deltaSeconds = elapsed / 1_000_000_000.0;
                lastNanos = now;

                if (Double.compare(deltaSeconds, 0.25) == 1) {
                    resetLastAngles();
                    continue;
                }

                MinecraftClient client = MinecraftClient.getInstance();
                Entity target = cachedBestTarget;
                if (shouldAimNow && target != null && client != null && client.player != null && client.world != null) {
                    applySmoothRotation(client, cfg, target, deltaSeconds);
                } else {
                    resetLastAngles();
                }
            }
        }, "AimHelper-RefreshThread");
        aimThread.setDaemon(true);
        aimThread.start();
    }

    private static void resetLastAngles() {
        lastSetYaw = Float.NaN;
        lastSetPitch = Float.NaN;
    }
    private void updateMaceShield(MinecraftClient client, AimConfig cfg) {
        ClientPlayerEntity self = client.player;
        if (self == null || client.world == null) return;

        PlayerEntity threateningAttacker = null;
        double closestThreatDist = cfg.maceDetectRange + 1.0;

        for (PlayerEntity other : client.world.getPlayers()) {
            if (other == self || !other.isAlive()) continue;

            UUID id = other.getUuid();
            double curY = other.getY();
            double peak = playerPeakY.getOrDefault(id, curY);

            if (other.isOnGround() || other.isGliding() || other.isTouchingWater() || Double.compare(other.getVelocity().y, 0.0) == 1) {
                peak = curY;
            } else if (Double.compare(curY, peak) == 1) {
                peak = curY;
            }
            playerPeakY.put(id, peak);

            double fallDist = peak - curY;
            boolean holdingMace = other.getMainHandStack().isOf(Items.MACE);
            double dy = curY - self.getY();
            double horizDist = Math.hypot(other.getX() - self.getX(), other.getZ() - self.getZ());
            double totalDist = self.distanceTo(other);

            if (holdingMace && Double.compare(fallDist, 1.5) == 1 && Double.compare(dy, 1.2) == 1
                    && Double.compare(horizDist, 6.5) != 1 && Double.compare(totalDist, cfg.maceDetectRange) != 1) {
                double downSpeed = Math.max(0.35, -other.getVelocity().y);
                double ticksToImpact = dy / downSpeed;

                if (Double.compare(ticksToImpact, cfg.maceRaiseTicks) != 1 && Double.compare(totalDist, closestThreatDist) == -1) {
                    closestThreatDist = totalDist;
                    threateningAttacker = other;
                }
            }
        }

        if (threateningAttacker == null || !isUnableToDodge(self)) {
            releaseMaceShield(client, cfg);
            return;
        }

        int shieldSlot = findReadyShieldSlot(self);
        if (shieldSlot == -1) {
            releaseMaceShield(client, cfg);
            return;
        }

        if (shieldSlot != -2) {
            if (previousHotbarSlot == -1) {
                previousHotbarSlot = self.getInventory().getSelectedSlot();
            }
            self.getInventory().setSelectedSlot(shieldSlot);
        }

        blockingMace = true;
        client.options.useKey.setPressed(true);

        Vec3d eyePos = self.getEyePos();
        Vec3d targetCenter = threateningAttacker.getBoundingBox().getCenter();
        double diffX = targetCenter.x - eyePos.x;
        double diffY = targetCenter.y - eyePos.y;
        double diffZ = targetCenter.z - eyePos.z;
        double distXZ = Math.sqrt(diffX * diffX + diffZ * diffZ);

        float targetYaw = (float) (MathHelper.atan2(diffZ, diffX) * (180.0 / Math.PI)) - 90.0F;
        float targetPitch = (float) (-(MathHelper.atan2(diffY, distXZ) * (180.0 / Math.PI)));

        self.setYaw(targetYaw);
        self.setPitch(MathHelper.clamp(targetPitch, -90.0F, 90.0F));
    }

    private static boolean isUnableToDodge(ClientPlayerEntity self) {
        if (self.isGliding()) return false;
        if (!self.isOnGround()) return true;
        Vec3d vel = self.getVelocity();
        double horizSpeed = Math.hypot(vel.x, vel.z);
        return Double.compare(horizSpeed, 0.14) == -1;
    }

    private static int findReadyShieldSlot(ClientPlayerEntity self) {
        ItemStack offhand = self.getOffHandStack();
        if (offhand.isOf(Items.SHIELD) && !self.getItemCooldownManager().isCoolingDown(offhand)) {
            return -2;
        }
        for (int i = 0; i != 9; i++) {
            ItemStack stack = self.getInventory().getStack(i);
            if (stack.isOf(Items.SHIELD) && !self.getItemCooldownManager().isCoolingDown(stack)) {
                return i;
            }
        }
        return -1;
    }

    private static void releaseMaceShield(MinecraftClient client, AimConfig cfg) {
        if (!blockingMace) return;
        blockingMace = false;
        if (client != null && client.options != null) {
            client.options.useKey.setPressed(false);
        }
        if (cfg.maceSwapBack && previousHotbarSlot != -1 && client != null && client.player != null) {
            client.player.getInventory().setSelectedSlot(previousHotbarSlot);
        }
        previousHotbarSlot = -1;
    }
    private boolean shouldAim(MinecraftClient client, AimConfig cfg) {
        ClientPlayerEntity player = client.player;

        if (cfg.stopWhenUse) {
            if (player.isUsingItem() && !isAllowedUseItem(player.getActiveItem())) {
                return false;
            }
            if (player.isGliding() && !isElytraOverrideActive(player, cfg)) {
                return false;
            }
        }

        if (cfg.mode == AimConfig.PrimaryMode.AD) {
            if (!client.options.leftKey.isPressed() && !client.options.rightKey.isPressed()) return false;
        }

        if (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE) {
            boolean pressingMoveKey = client.options.forwardKey.isPressed()
                    || client.options.backKey.isPressed()
                    || client.options.leftKey.isPressed()
                    || client.options.rightKey.isPressed()
                    || client.options.jumpKey.isPressed();
            Vec3d vel = player.getVelocity();
            boolean hasVelocity = Double.compare(Math.hypot(vel.x, vel.z), 0.005) == 1
                    || Double.compare(Math.abs(vel.y + 0.0784), 0.01) == 1;
            if (!pressingMoveKey && !hasVelocity) return false;
        }

        return true;
    }

    private boolean isElytraOverrideActive(ClientPlayerEntity player, AimConfig cfg) {
        if (!player.isGliding()) return false;
        if (cfg.elytraAssist) return true;
        if (!cfg.elytraEnabled) return false;

        ItemStack main = player.getMainHandStack();
        ItemStack off = player.getOffHandStack();
        boolean hasSpear = cfg.elytraSpear && (isSpearOrTrident(main) || isSpearOrTrident(off));
        boolean hasMace = cfg.elytraMace && (main.isOf(Items.MACE) || off.isOf(Items.MACE));
        return hasSpear || hasMace;
    }

    private double getEffectiveElytraRange(ClientPlayerEntity player, AimConfig cfg) {
        if (!isElytraOverrideActive(player, cfg)) return -1.0;
        return cfg.elytraAssist ? cfg.elytraAssistRange : cfg.elytraRange;
    }

    private boolean isSpearOrTrident(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.isOf(Items.TRIDENT)) return true;
        return Registries.ITEM.getId(stack.getItem()).getPath().contains("spear");
    }

    private boolean isAllowedUseItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        return stack.isOf(Items.SHIELD) || isSpearOrTrident(stack);
    }

    private boolean isValidTarget(Entity entity, ClientPlayerEntity player, AimConfig cfg) {
        if (entity == null || entity == player || !entity.isAlive() || entity.isRemoved()) return false;
        if (entity instanceof MannequinEntity) return !cfg.ignoreMannequin;
        if (entity instanceof PlayerEntity targetPlayer) {
            if (cfg.ignoreCreativeSpectator && (targetPlayer.isCreative() || targetPlayer.isSpectator())) return false;
            return !(cfg.ignoreSleeping && targetPlayer.isSleeping());
        }
        boolean isNonAI = !(entity instanceof LivingEntity) || (entity instanceof ArmorStandEntity);
        if (isNonAI) {
            return !cfg.ignoreNonAI && (entity.canHit() || Float.compare(entity.getWidth(), 0.4f) != -1);
        }
        LivingEntity living = (LivingEntity) entity;
        if (cfg.ignoreSleeping && living.isSleeping()) return false;
        boolean isHostile = (entity instanceof Monster) || (entity.getType().getSpawnGroup() == SpawnGroup.MONSTER);
        return isHostile ? !cfg.ignoreHostiles : !cfg.ignoreMobs;
    }

    private static Vec3d computeLocatePoint(Box box, Vec3d eyePos, AimConfig.LocatePoint locate) {
        Vec3d center = box.getCenter();
        double insetX = (box.maxX - box.minX) * 0.25;
        double insetZ = (box.maxZ - box.minZ) * 0.25;
        double minMidY = MathHelper.lerp(0.35, box.minY, box.maxY);
        double maxMidY = MathHelper.lerp(0.65, box.minY, box.maxY);

        double clampedX = MathHelper.clamp(eyePos.x, box.minX + insetX, box.maxX - insetX);
        double clampedY = MathHelper.clamp(eyePos.y, minMidY, maxMidY);
        double clampedZ = MathHelper.clamp(eyePos.z, box.minZ + insetZ, box.maxZ - insetZ);

        boolean idleEyeAura = (stillSinceMillis != 0L)
                && (Long.compare(System.currentTimeMillis() - stillSinceMillis, 4000L) != -1);

        return switch (locate) {
            case NEAREST_POINT -> idleEyeAura
                    ? new Vec3d(center.x, MathHelper.lerp(0.88, box.minY, box.maxY), center.z)
                    : new Vec3d(clampedX, clampedY, clampedZ);
            case MIDDLE -> center;
            case HEAD -> new Vec3d(clampedX, MathHelper.lerp(0.75, box.minY, box.maxY), clampedZ);
            case LEGS -> new Vec3d(clampedX, MathHelper.lerp(0.25, box.minY, box.maxY), clampedZ);
        };
    }

    private Entity findBestTarget(MinecraftClient client, AimConfig cfg) {
        ClientPlayerEntity player = client.player;
        double elytraOverrideRange = getEffectiveElytraRange(player, cfg);
        boolean elytraActive = Double.compare(elytraOverrideRange, 0.0) != -1;

        double minDist = elytraActive ? 0.0 : cfg.minDistance;
        double maxDist = elytraActive ? elytraOverrideRange : cfg.distance;
        double fov = elytraActive ? 360.0 : cfg.fov;
        if (fov == 0.0 || maxDist == 0.0) return null;

        Vec3d eyePos = player.getEyePos();
        float yawRad = (float) Math.toRadians(player.getYaw());
        float pitchRad = (float) Math.toRadians(player.getPitch());
        double cosPitch = Math.cos(pitchRad);
        Vec3d lookVec = new Vec3d(-Math.sin(yawRad) * cosPitch, -Math.sin(pitchRad), Math.cos(yawRad) * cosPitch).normalize();

        Entity best = null;
        double smallestAngle = (fov / 2.0) + 0.001;

        for (Entity entity : client.world.getEntities()) {
            if (!isValidTarget(entity, player, cfg)) continue;
            if (cfg.lockMode && lockedTargetUuid != null && !entity.getUuid().equals(lockedTargetUuid)) continue;

            Box box = entity.getBoundingBox();
            if (box.getAverageSideLength() == 0.0) continue;

            Vec3d aimPoint = computeLocatePoint(box, eyePos, cfg.locatePoint);
            double dist = eyePos.distanceTo(aimPoint);
            if (Double.compare(dist, minDist) == -1 || Double.compare(dist, maxDist) == 1) continue;

            Vec3d dir = aimPoint.subtract(eyePos).normalize();
            double angle = Math.toDegrees(Math.acos(MathHelper.clamp(lookVec.dotProduct(dir), -1.0, 1.0)));
            if (Double.compare(angle, smallestAngle) == -1) {
                smallestAngle = angle;
                best = entity;
            }
        }

        if (best != null && cfg.lockMode && lockedTargetUuid == null) {
            lockedTargetUuid = best.getUuid();
        }
        return best;
    }

    private static void applySmoothRotation(MinecraftClient client, AimConfig cfg, Entity target, double deltaSeconds) {
        ClientPlayerEntity player = client.player;
        if (player == null || !target.isAlive() || target.isRemoved()) return;

        Vec3d eyePos = player.getEyePos();
        Vec3d bestPoint = computeLocatePoint(target.getBoundingBox(), eyePos, cfg.locatePoint);

        float currentYaw = player.getYaw();
        float currentPitch = player.getPitch();

        float userYawMove = Float.isNaN(lastSetYaw) ? 0.0f : Math.abs(MathHelper.wrapDegrees(currentYaw - lastSetYaw));
        float userPitchMove = Float.isNaN(lastSetPitch) ? 0.0f : Math.abs(currentPitch - lastSetPitch);
        float userInputMag = (float) Math.hypot(userYawMove, userPitchMove);

        float resistanceFactor = 1.0f;
        if (cfg.mouseResistance != 100 && Float.compare(userInputMag, 0.05f) == 1) {
            float userActivity = MathHelper.clamp(userInputMag / 2.5f, 0.0f, 1.0f);
            resistanceFactor = MathHelper.lerp(userActivity, 1.0f, cfg.mouseResistance / 100.0f);
        }
        if (Float.compare(resistanceFactor, 0.001f) != 1) {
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
        float totalDiff = (float) Math.hypot(deltaYaw, deltaPitch);

        if (Float.compare(totalDiff, 0.001f) == 1) {
            float scale = Math.min(1.0f, maxStep / totalDiff);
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
