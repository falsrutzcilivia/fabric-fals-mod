package com.fals.aimhelper;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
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

public class AimHelperClient implements ClientModInitializer {

    private static KeyBinding toggleKey;
    private static KeyBinding stopTimerKey;
    private static KeyBinding unlockTargetKey;
    private static KeyBinding maceToggleKey;
    private static KeyBinding openConfigKey;

    private static boolean afkMode = false;
    private static long timerEndMillis = 0L;
    private static UUID lockedTargetUuid = null;

    private static long lastFrameNanos = 0L;
    private static float lastSetYaw = Float.NaN;
    private static float lastSetPitch = Float.NaN;

    private static final Map<UUID, Double> playerPeakY = new HashMap<>();
    private static boolean blockingMace = false;
    private static int previousHotbarSlot = -1;

    public static void clearLockedTarget() {
        lockedTargetUuid = null;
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
                    if (!cfg.enabled) lockedTargetUuid = null;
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
                if (timerEndMillis > 0L) {
                    timerEndMillis = 0L;
                    lockedTargetUuid = null;
                    if (client.player != null) {
                        client.player.sendMessage(Text.literal("§7[AimHelper] §cTimer Stopped"), true);
                    }
                }
            }

            while (unlockTargetKey.wasPressed()) {
                lockedTargetUuid = null;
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
                    releaseMaceShield(client, cfg);
                    return;
                }
            }

            if (cfg.autoMaceBlock) {
                updateMaceShield(client, cfg);
            } else {
                releaseMaceShield(client, cfg);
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

            if (afkMode || blockingMace || client.player == null || client.world == null || client.currentScreen != null) {
                resetLastAngles();
                return;
            }

            boolean active = switch (cfg.activationMode) {
                case TOGGLE -> cfg.enabled;
                case HOLD -> toggleKey.isPressed();
                case TIMER -> {
                    if (timerEndMillis > 0L && System.currentTimeMillis() < timerEndMillis) {
                        yield true;
                    } else {
                        if (timerEndMillis > 0L) {
                            timerEndMillis = 0L;
                            lockedTargetUuid = null;
                        }
                        yield false;
                    }
                }
            };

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

            if (other.isOnGround() || other.isGliding() || other.isTouchingWater() || other.getVelocity().y > 0.0) {
                peak = curY;
            } else if (curY > peak) {
                peak = curY;
            }
            playerPeakY.put(id, peak);

            double fallDist = peak - curY;
            boolean holdingMace = other.getMainHandStack().isOf(Items.MACE);
            double dy = curY - self.getY();
            double horizDist = Math.hypot(other.getX() - self.getX(), other.getZ() - self.getZ());
            double totalDist = self.distanceTo(other);

            if (holdingMace && fallDist > 1.5 && dy > 1.2 && horizDist <= 6.5 && totalDist <= cfg.maceDetectRange) {
                double downSpeed = Math.max(0.35, -other.getVelocity().y);
                double ticksToImpact = dy / downSpeed;

                if (ticksToImpact <= cfg.maceRaiseTicks && totalDist < closestThreatDist) {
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

        if (shieldSlot >= 0) {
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
        return horizSpeed < 0.14;
    }

    private static int findReadyShieldSlot(ClientPlayerEntity self) {
        ItemStack offhand = self.getOffHandStack();
        if (offhand.isOf(Items.SHIELD) && !self.getItemCooldownManager().isCoolingDown(offhand)) {
            return -2;
        }
        for (int i = 0; i < 9; i++) {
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

        if (isHoldingElytraSpear(player, cfg)) {
            return true;
        }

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

    private boolean isHoldingElytraSpear(ClientPlayerEntity player, AimConfig cfg) {
        if (!cfg.elytraSpear || !player.isGliding()) return false;
        return isSpearOrTrident(player.getMainHandStack()) || isSpearOrTrident(player.getOffHandStack());
    }

    private boolean isSpearOrTrident(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.isOf(Items.TRIDENT)) return true;
        String path = Registries.ITEM.getId(stack.getItem()).getPath();
        return path.contains("spear");
    }

    private boolean isAllowedUseItem(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (stack.isOf(Items.SHIELD)) return true;
        return isSpearOrTrident(stack);
    }

    private boolean isValidTarget(Entity entity, ClientPlayerEntity player, AimConfig cfg) {
        if (entity == null || entity == player || !entity.isAlive() || entity.isRemoved()) {
            return false;
        }

        if (entity instanceof MannequinEntity) {
            return !cfg.ignoreMannequin;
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

    private Vec3d computeLocatePoint(Box box, Vec3d eyePos, AimConfig.LocatePoint locate) {
        double centerX = (box.minX + box.maxX) * 0.5;
        double centerY = (box.minY + box.maxY) * 0.5;
        double centerZ = (box.minZ + box.maxZ) * 0.5;

        double clampedX = MathHelper.clamp(eyePos.x, box.minX, box.maxX);
        double clampedY = MathHelper.clamp(eyePos.y, box.minY, box.maxY);
        double clampedZ = MathHelper.clamp(eyePos.z, box.minZ, box.maxZ);

        return switch (locate) {
            case NEAREST_POINT -> new Vec3d(clampedX, clampedY, clampedZ);
            case MIDDLE -> new Vec3d(centerX, centerY, centerZ);
            case HEAD -> new Vec3d(clampedX, MathHelper.lerp(0.75, box.minY, box.maxY), clampedZ);
            case LEGS -> new Vec3d(clampedX, MathHelper.lerp(0.25, box.minY, box.maxY), clampedZ);
        };
    }

    private void processAim(MinecraftClient client, AimConfig cfg, double deltaSeconds, float tickDelta) {
        ClientPlayerEntity player = client.player;
        boolean elytraSpearActive = isHoldingElytraSpear(player, cfg);

        double effectiveMinDist = elytraSpearActive ? 0.0 : cfg.minDistance;
        double effectiveMaxDist = elytraSpearActive ? 16.0 : cfg.distance;
        double effectiveFov = elytraSpearActive ? 360.0 : cfg.fov;

        if (effectiveFov == 0.0 || effectiveMaxDist == 0.0) {
            resetLastAngles();
            return;
        }

        Vec3d playerLerpedPos = player.getLerpedPos(tickDelta);
        Vec3d eyePos = new Vec3d(
                playerLerpedPos.x,
                playerLerpedPos.y + player.getStandingEyeHeight(),
                playerLerpedPos.z
        );

        float yawRad = (float) Math.toRadians(player.getYaw());
        float pitchRad = (float) Math.toRadians(player.getPitch());
        double cosPitch = Math.cos(pitchRad);
        Vec3d lookVec = new Vec3d(
                -Math.sin(yawRad) * cosPitch,
                -Math.sin(pitchRad),
                Math.cos(yawRad) * cosPitch
        ).normalize();

        double maxHalfAngle = effectiveFov / 2.0;

        Entity bestTarget = null;
        Vec3d bestPoint = null;
        double smallestAngle = maxHalfAngle + 0.001;

        for (Entity entity : client.world.getEntities()) {
            if (!isValidTarget(entity, player, cfg)) {
                continue;
            }

            if (cfg.lockMode && lockedTargetUuid != null && !entity.getUuid().equals(lockedTargetUuid)) {
                continue;
            }

            Vec3d targetLerpedPos = entity.getLerpedPos(tickDelta);
            double halfWidth = entity.getWidth() / 2.0;
            double height = entity.getHeight();
            if (halfWidth == 0.0 || height == 0.0) continue;

            Box box = new Box(
                    targetLerpedPos.x - halfWidth,
                    targetLerpedPos.y,
                    targetLerpedPos.z - halfWidth,
                    targetLerpedPos.x + halfWidth,
                    targetLerpedPos.y + height,
                    targetLerpedPos.z + halfWidth
            );

            Vec3d aimPoint = computeLocatePoint(box, eyePos, cfg.locatePoint);

            double dist = eyePos.distanceTo(aimPoint);
            if (Double.compare(dist, effectiveMinDist) == -1 || Double.compare(dist, effectiveMaxDist) == 1) {
                continue;
            }

            Vec3d dirToTarget = aimPoint.subtract(eyePos).normalize();
            double dot = MathHelper.clamp(lookVec.dotProduct(dirToTarget), -1.0, 1.0);
            double angle = Math.toDegrees(Math.acos(dot));

            if (Double.compare(angle, smallestAngle) == -1) {
                smallestAngle = angle;
                bestTarget = entity;
                bestPoint = aimPoint;
            }
        }

        if (bestTarget == null || bestPoint == null) {
            resetLastAngles();
            return;
        }

        if (cfg.lockMode && lockedTargetUuid == null) {
            lockedTargetUuid = bestTarget.getUuid();
        }

        float currentYaw = player.getYaw();
        float currentPitch = player.getPitch();

        float userYawMove = Float.isNaN(lastSetYaw) ? 0.0f : Math.abs(MathHelper.wrapDegrees(currentYaw - lastSetYaw));
        float userPitchMove = Float.isNaN(lastSetPitch) ? 0.0f : Math.abs(currentPitch - lastSetPitch);
        float userInputMagnitude = (float) Math.hypot(userYawMove, userPitchMove);

        float resistanceFactor = 1.0f;
        if (cfg.mouseResistance != 100 && Float.compare(userInputMagnitude, 0.05f) == 1) {
            float userActivity = MathHelper.clamp(userInputMagnitude / 2.5f, 0.0f, 1.0f);
            float resistRatio = cfg.mouseResistance / 100.0f;
            resistanceFactor = MathHelper.lerp(userActivity, 1.0f, resistRatio);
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

        float maxStepThisFrame = (float) (cfg.speed * deltaSeconds * resistanceFactor);
        float totalAngleDiff = (float) Math.hypot(deltaYaw, deltaPitch);

        if (Float.compare(totalAngleDiff, 0.001f) == 1) {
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
