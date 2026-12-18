package com.fals.aimhelper;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

public class ModMenuIntegration {

    public static Screen createConfigScreen(Screen parent) {
        return new AimConfigScreen(parent);
    }

    private static class AimConfigScreen extends Screen {
        private final Screen parent;

        protected AimConfigScreen(Screen parent) {
            super(Text.literal("AimHelper Settings"));
            this.parent = parent;
        }

        @Override
        protected void init() {
            AimConfig cfg = AimConfig.INSTANCE;
            int centerX = this.width / 2 - 100;
            int y = 28;
            int step = 24;

            // 1. Enabled Toggle
            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal("Aim Assist: " + (cfg.enabled ? "ON" : "OFF")),
                    btn -> {
                        cfg.enabled = !cfg.enabled;
                        btn.setMessage(Text.literal("Aim Assist: " + (cfg.enabled ? "ON" : "OFF")));
                    }).dimensions(centerX, y, 200, 20).build());
            y += step;

            // 2. FOV Slider (0 - 360°)
            this.addDrawableChild(new SliderWidget(centerX, y, 200, 20,
                    Text.literal("FOV: " + cfg.fov + "°"), cfg.fov / 360.0) {
                @Override
                protected void updateMessage() {
                    setMessage(Text.literal("FOV: " + cfg.fov + "°"));
                }

                @Override
                protected void applyValue() {
                    cfg.fov = (int) Math.round(this.value * 360.0);
                }
            });
            y += step;

            // 3. Speed Slider (20 - 3600°/s)
            this.addDrawableChild(new SliderWidget(centerX, y, 200, 20,
                    Text.literal("Speed: " + cfg.speed + "°/s"), (cfg.speed - 20) / 3580.0) {
                @Override
                protected void updateMessage() {
                    setMessage(Text.literal("Speed: " + cfg.speed + "°/s"));
                }

                @Override
                protected void applyValue() {
                    cfg.speed = 20 + (int) Math.round(this.value * 3580.0);
                }
            });
            y += step;

            // 4. Distance Slider (0.0 - 36.0 blocks)
            this.addDrawableChild(new SliderWidget(centerX, y, 200, 20,
                    Text.literal(String.format("Distance: %.1f blocks", cfg.distance)), cfg.distance / 36.0) {
                @Override
                protected void updateMessage() {
                    setMessage(Text.literal(String.format("Distance: %.1f blocks", cfg.distance)));
                }

                @Override
                protected void applyValue() {
                    cfg.distance = Math.round(this.value * 360.0) / 10.0;
                }
            });
            y += step;

            // 5. Mode (All / WS)
            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal("Mode: " + (cfg.mode == AimConfig.PrimaryMode.ALL ? "All" : "WS")),
                    btn -> {
                        cfg.mode = (cfg.mode == AimConfig.PrimaryMode.ALL)
                                ? AimConfig.PrimaryMode.WS
                                : AimConfig.PrimaryMode.ALL;
                        btn.setMessage(Text.literal("Mode: " + (cfg.mode == AimConfig.PrimaryMode.ALL ? "All" : "WS")));
                    }).dimensions(centerX, y, 200, 20).build());
            y += step;

            // 6. Mode Secondary (Only When Move / Always)
            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal("Move Mode: " + (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE ? "Only When Move" : "Always")),
                    btn -> {
                        cfg.modeSecondary = (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE)
                                ? AimConfig.SecondaryMode.ALWAYS
                                : AimConfig.SecondaryMode.ONLY_WHEN_MOVE;
                        btn.setMessage(Text.literal("Move Mode: " + (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE ? "Only When Move" : "Always")));
                    }).dimensions(centerX, y, 200, 20).build());
            y += step;

            // 7. Stop When Use (True / False)
            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal("Stop When Use: " + (cfg.stopWhenUse ? "True" : "False")),
                    btn -> {
                        cfg.stopWhenUse = !cfg.stopWhenUse;
                        btn.setMessage(Text.literal("Stop When Use: " + (cfg.stopWhenUse ? "True" : "False")));
                    }).dimensions(centerX, y, 200, 20).build());
            y += step + 4;

            // Save & Close
            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal("Save & Close"),
                    btn -> {
                        AimConfig.save();
                        if (this.client != null) {
                            this.client.setScreen(this.parent);
                        }
                    }).dimensions(centerX, y, 200, 20).build());
        }

        @Override
        public void close() {
            AimConfig.save();
            if (this.client != null) {
                this.client.setScreen(this.parent);
            }
        }
    }
}
