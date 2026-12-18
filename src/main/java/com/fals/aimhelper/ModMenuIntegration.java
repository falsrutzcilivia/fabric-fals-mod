package com.fals.aimhelper;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.text.Text;

public class ModMenuIntegration {

    public static Screen createConfigScreen(Screen parent) {
        return new AimConfigScreen(parent, 0);
    }

    private static class AimConfigScreen extends Screen {
        private final Screen parent;
        private final int page; // 0 = Aim, 1 = Modes, 2 = Sorts

        protected AimConfigScreen(Screen parent, int page) {
            super(Text.literal("AimHelper Settings"));
            this.parent = parent;
            this.page = page;
        }

        @Override
        protected void init() {
            AimConfig cfg = AimConfig.INSTANCE;
            int centerX = this.width / 2 - 105;
            int y = 10;
            int step = 22;

            // Top 3-Tab Switcher: [ Aim ] | [ Modes ] | [ Sorts ]
            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal(page == 0 ? "§a[ Aim ]" : "Aim"),
                    btn -> {
                        if (this.client != null && page != 0) {
                            this.client.setScreen(new AimConfigScreen(this.parent, 0));
                        }
                    }).dimensions(centerX, y, 68, 20).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal(page == 1 ? "§a[ Modes ]" : "Modes"),
                    btn -> {
                        if (this.client != null && page != 1) {
                            this.client.setScreen(new AimConfigScreen(this.parent, 1));
                        }
                    }).dimensions(centerX + 71, y, 68, 20).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal(page == 2 ? "§a[ Sorts ]" : "Sorts"),
                    btn -> {
                        if (this.client != null && page != 2) {
                            this.client.setScreen(new AimConfigScreen(this.parent, 2));
                        }
                    }).dimensions(centerX + 142, y, 68, 20).build());

            y += step + 3;

            if (page == 0) {
                // === PAGE 0: AIM & REFRESH ===
                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Aim Assist: " + (cfg.enabled ? "ON" : "OFF")),
                        btn -> {
                            cfg.enabled = !cfg.enabled;
                            btn.setMessage(Text.literal("Aim Assist: " + (cfg.enabled ? "ON" : "OFF")));
                        }).dimensions(centerX, y, 210, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Key Mode: " + (cfg.activationMode == AimConfig.ActivationMode.TOGGLE ? "Toggle" : "Hold")),
                        btn -> {
                            cfg.activationMode = (cfg.activationMode == AimConfig.ActivationMode.TOGGLE)
                                    ? AimConfig.ActivationMode.HOLD
                                    : AimConfig.ActivationMode.TOGGLE;
                            btn.setMessage(Text.literal("Key Mode: " + (cfg.activationMode == AimConfig.ActivationMode.TOGGLE ? "Toggle" : "Hold")));
                        }).dimensions(centerX, y, 210, 20).build());
                y += step;

                this.addDrawableChild(new SliderWidget(centerX, y, 210, 20,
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

                this.addDrawableChild(new SliderWidget(centerX, y, 210, 20,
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

                this.addDrawableChild(new SliderWidget(centerX, y, 210, 20,
                        Text.literal("Refresh Rate: " + cfg.refreshRate + " Hz"), (cfg.refreshRate - 20) / 3580.0) {
                    @Override
                    protected void updateMessage() {
                        setMessage(Text.literal("Refresh Rate: " + cfg.refreshRate + " Hz"));
                    }

                    @Override
                    protected void applyValue() {
                        cfg.refreshRate = 20 + (int) Math.round(this.value * 3580.0);
                    }
                });
                y += step;

                this.addDrawableChild(new SliderWidget(centerX, y, 210, 20,
                        Text.literal(cfg.minDistance <= 0.001 ? "Min Distance: OFF" : String.format("Min Distance: %.2f blocks", cfg.minDistance)),
                        cfg.minDistance / 1.0) {
                    @Override
                    protected void updateMessage() {
                        setMessage(Text.literal(cfg.minDistance <= 0.001 ? "Min Distance: OFF" : String.format("Min Distance: %.2f blocks", cfg.minDistance)));
                    }

                    @Override
                    protected void applyValue() {
                        cfg.minDistance = Math.round(this.value * 20.0) / 20.0;
                    }
                });
                y += step;

                this.addDrawableChild(new SliderWidget(centerX, y, 210, 20,
                        Text.literal(String.format("Max Distance: %.1f blocks", cfg.distance)), cfg.distance / 36.0) {
                    @Override
                    protected void updateMessage() {
                        setMessage(Text.literal(String.format("Max Distance: %.1f blocks", cfg.distance)));
                    }

                    @Override
                    protected void applyValue() {
                        cfg.distance = Math.round(this.value * 360.0) / 10.0;
                    }
                });
                y += step;

                this.addDrawableChild(new SliderWidget(centerX, y, 210, 20,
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
                y += step + 3;

            } else if (page == 1) {
                // === PAGE 1: MODES & ELYTRA SPEAR ===
                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Mode: " + (cfg.mode == AimConfig.PrimaryMode.ALL ? "All" : "AD")),
                        btn -> {
                            cfg.mode = (cfg.mode == AimConfig.PrimaryMode.ALL)
                                    ? AimConfig.PrimaryMode.AD
                                    : AimConfig.PrimaryMode.ALL;
                            btn.setMessage(Text.literal("Mode: " + (cfg.mode == AimConfig.PrimaryMode.ALL ? "All" : "AD")));
                        }).dimensions(centerX, y, 210, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Move Mode: " + (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE ? "Only When Move" : "Always")),
                        btn -> {
                            cfg.modeSecondary = (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE)
                                    ? AimConfig.SecondaryMode.ALWAYS
                                    : AimConfig.SecondaryMode.ONLY_WHEN_MOVE;
                            btn.setMessage(Text.literal("Move Mode: " + (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE ? "Only When Move" : "Always")));
                        }).dimensions(centerX, y, 210, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Stop When Use: " + (cfg.stopWhenUse ? "True" : "False")),
                        btn -> {
                            cfg.stopWhenUse = !cfg.stopWhenUse;
                            btn.setMessage(Text.literal("Stop When Use: " + (cfg.stopWhenUse ? "True" : "False")));
                        }).dimensions(centerX, y, 210, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Elytra Spear (16m): " + (cfg.elytraSpear ? "True" : "False")),
                        btn -> {
                            cfg.elytraSpear = !cfg.elytraSpear;
                            btn.setMessage(Text.literal("Elytra Spear (16m): " + (cfg.elytraSpear ? "True" : "False")));
                        }).dimensions(centerX, y, 210, 20).build());
                y += step + 4;

            } else {
                // === PAGE 2: SORTS (True = Ignore / Will Not Aim, False = Will Aim) ===
                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Creative/Spectator: " + (cfg.ignoreCreativeSpectator ? "True" : "False")),
                        btn -> {
                            cfg.ignoreCreativeSpectator = !cfg.ignoreCreativeSpectator;
                            btn.setMessage(Text.literal("Creative/Spectator: " + (cfg.ignoreCreativeSpectator ? "True" : "False")));
                        }).dimensions(centerX, y, 210, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Sleeping: " + (cfg.ignoreSleeping ? "True" : "False")),
                        btn -> {
                            cfg.ignoreSleeping = !cfg.ignoreSleeping;
                            btn.setMessage(Text.literal("Sleeping: " + (cfg.ignoreSleeping ? "True" : "False")));
                        }).dimensions(centerX, y, 210, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Non-AI: " + (cfg.ignoreNonAI ? "True" : "False")),
                        btn -> {
                            cfg.ignoreNonAI = !cfg.ignoreNonAI;
                            btn.setMessage(Text.literal("Non-AI: " + (cfg.ignoreNonAI ? "True" : "False")));
                        }).dimensions(centerX, y, 210, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Mobs: " + (cfg.ignoreMobs ? "True" : "False")),
                        btn -> {
                            cfg.ignoreMobs = !cfg.ignoreMobs;
                            btn.setMessage(Text.literal("Mobs: " + (cfg.ignoreMobs ? "True" : "False")));
                        }).dimensions(centerX, y, 210, 20).build());
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Hostiles: " + (cfg.ignoreHostiles ? "True" : "False")),
                        btn -> {
                            cfg.ignoreHostiles = !cfg.ignoreHostiles;
                            btn.setMessage(Text.literal("Hostiles: " + (cfg.ignoreHostiles ? "True" : "False")));
                        }).dimensions(centerX, y, 210, 20).build());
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
                    }).dimensions(centerX, y, 210, 20).build());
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
