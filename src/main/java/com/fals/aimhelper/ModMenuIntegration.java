package com.fals.aimhelper;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

public class ModMenuIntegration {

    public static Screen createConfigScreen(Screen parent) {
        return new AimConfigScreen(parent, false);
    }

    private static class AimConfigScreen extends Screen {
        private final Screen parent;
        private final boolean showSortsPage;

        protected AimConfigScreen(Screen parent, boolean showSortsPage) {
            super(Text.literal("AimHelper Settings"));
            this.parent = parent;
            this.showSortsPage = showSortsPage;
        }

        @Override
        protected void init() {
            AimConfig cfg = AimConfig.INSTANCE;
            int centerX = this.width / 2 - 100;
            int y = 12;
            int step = 22;

            // Top Tab Switcher: [ General ] | [ Sorts ]
            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal(showSortsPage ? "General" : "§a[ General ]"),
                    btn -> {
                        if (this.client != null && showSortsPage) {
                            this.client.setScreen(new AimConfigScreen(this.parent, false));
                        }
                    }).dimensions(centerX, y, 98, 20).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal(showSortsPage ? "§a[ Sorts ]" : "Sorts"),
                    btn -> {
                        if (this.client != null && !showSortsPage) {
                            this.client.setScreen(new AimConfigScreen(this.parent, true));
                        }
                    }).dimensions(centerX + 102, y, 98, 20).build());

            y += step + 4;

            if (!showSortsPage) {
                // === PAGE 1: GENERAL ===
                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Aim Assist: " + (cfg.enabled ? "ON" : "OFF")),
                        btn -> {
                            cfg.enabled = !cfg.enabled;
                            btn.setMessage(Text.literal("Aim Assist: " + (cfg.enabled ? "ON" : "OFF")));
                        }).dimensions(centerX, y, 200, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Key Mode: " + (cfg.activationMode == AimConfig.ActivationMode.TOGGLE ? "Toggle" : "Hold")),
                        btn -> {
                            cfg.activationMode = (cfg.activationMode == AimConfig.ActivationMode.TOGGLE)
                                    ? AimConfig.ActivationMode.HOLD
                                    : AimConfig.ActivationMode.TOGGLE;
                            btn.setMessage(Text.literal("Key Mode: " + (cfg.activationMode == AimConfig.ActivationMode.TOGGLE ? "Toggle" : "Hold")));
                        }).dimensions(centerX, y, 200, 20).build());
                y += step;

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

                this.addDrawableChild(new SliderWidget(centerX, y, 200, 20,
                        Text.literal("Mouse Resistance: " + cfg.mouseResistance + "%"), cfg.mouseResistance / 100.0) {
                    @Override
                    protected void updateMessage() {
                        setMessage(Text.literal("Mouse Resistance: " + cfg.mouseResistance + "%"));
                    }

                    @Override
                    protected void applyValue() {
                        cfg.mouseResistance = (int) Math.round(this.value * 100.0);
                    }
                });
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Mode: " + (cfg.mode == AimConfig.PrimaryMode.ALL ? "All" : "WS")),
                        btn -> {
                            cfg.mode = (cfg.mode == AimConfig.PrimaryMode.ALL)
                                    ? AimConfig.PrimaryMode.WS
                                    : AimConfig.PrimaryMode.ALL;
                            btn.setMessage(Text.literal("Mode: " + (cfg.mode == AimConfig.PrimaryMode.ALL ? "All" : "WS")));
                        }).dimensions(centerX, y, 200, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Move Mode: " + (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE ? "Only When Move" : "Always")),
                        btn -> {
                            cfg.modeSecondary = (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE)
                                    ? AimConfig.SecondaryMode.ALWAYS
                                    : AimConfig.SecondaryMode.ONLY_WHEN_MOVE;
                            btn.setMessage(Text.literal("Move Mode: " + (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE ? "Only When Move" : "Always")));
                        }).dimensions(centerX, y, 200, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Stop When Use: " + (cfg.stopWhenUse ? "True" : "False")),
                        btn -> {
                            cfg.stopWhenUse = !cfg.stopWhenUse;
                            btn.setMessage(Text.literal("Stop When Use: " + (cfg.stopWhenUse ? "True" : "False")));
                        }).dimensions(centerX, y, 200, 20).build());
                y += step + 4;

            } else {
                // === PAGE 2: SORTS (True = Ignore / Will Not Aim, False = Will Aim) ===
                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Creative/Spectator: " + (cfg.ignoreCreativeSpectator ? "True" : "False")),
                        btn -> {
                            cfg.ignoreCreativeSpectator = !cfg.ignoreCreativeSpectator;
                            btn.setMessage(Text.literal("Creative/Spectator: " + (cfg.ignoreCreativeSpectator ? "True" : "False")));
                        }).dimensions(centerX, y, 200, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Sleeping: " + (cfg.ignoreSleeping ? "True" : "False")),
                        btn -> {
                            cfg.ignoreSleeping = !cfg.ignoreSleeping;
                            btn.setMessage(Text.literal("Sleeping: " + (cfg.ignoreSleeping ? "True" : "False")));
                        }).dimensions(centerX, y, 200, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Non-AI: " + (cfg.ignoreNonAI ? "True" : "False")),
                        btn -> {
                            cfg.ignoreNonAI = !cfg.ignoreNonAI;
                            btn.setMessage(Text.literal("Non-AI: " + (cfg.ignoreNonAI ? "True" : "False")));
                        }).dimensions(centerX, y, 200, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Mobs: " + (cfg.ignoreMobs ? "True" : "False")),
                        btn -> {
                            cfg.ignoreMobs = !cfg.ignoreMobs;
                            btn.setMessage(Text.literal("Mobs: " + (cfg.ignoreMobs ? "True" : "False")));
                        }).dimensions(centerX, y, 200, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Hostiles: " + (cfg.ignoreHostiles ? "True" : "False")),
                        btn -> {
                            cfg.ignoreHostiles = !cfg.ignoreHostiles;
                            btn.setMessage(Text.literal("Hostiles: " + (cfg.ignoreHostiles ? "True" : "False")));
                        }).dimensions(centerX, y, 200, 20).build());
                y += step + 6;
            }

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
