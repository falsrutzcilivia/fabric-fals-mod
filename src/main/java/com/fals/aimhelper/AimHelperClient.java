    private void processAim(MinecraftClient client, AimConfig cfg) {
        if (cfg.fov == 0 || cfg.distance  cfg.distance) {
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

        // Release camera freely once crosshair is inside the target's hitbox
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
