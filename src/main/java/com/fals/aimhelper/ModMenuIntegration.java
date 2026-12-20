package com.fals.aimhelper;

import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.SliderWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;

public class ModMenuIntegration {

    public static Screen createConfigScreen(Screen parent) {
        return new AimConfigScreen(parent, 0, 0);
    }

    private static class AimConfigScreen extends Screen {
        private final Screen parent;
        private final int mainTab;
        private final int aimSubTab;
        private TextFieldWidget timerInput;

        protected AimConfigScreen(Screen parent, int mainTab, int aimSubTab) {
            super(Text.literal("AimHelper Settings"));
            this.parent = parent;
            this.mainTab = mainTab;
            this.aimSubTab = aimSubTab;
        }

        @Override
        protected void init() {
            AimConfig cfg = AimConfig.INSTANCE;
            int centerX = this.width / 2 - 100;
            int y = 8;
            int step = 20;

            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal(mainTab == 0 ? "§a[ Aim Assist ]" : "Aim Assist"),
                    btn -> {
                        if (this.client != null && mainTab != 0) {
                            this.client.setScreen(new AimConfigScreen(this.parent, 0, aimSubTab));
                        }
                    }).dimensions(centerX, y, 98, 17).build());

            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal(mainTab == 1 ? "§a[ Mace Shield ]" : "Mace Shield"),
                    btn -> {
                        if (this.client != null && mainTab != 1) {
                            this.client.setScreen(new AimConfigScreen(this.parent, 1, aimSubTab));
                        }
                    }).dimensions(centerX + 102, y, 98, 17).build());

            y += 20;

            if (mainTab == 0) {
                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal(aimSubTab == 0 ? "§e[ Aim ]" : "Aim"),
                        btn -> {
                            if (this.client != null && aimSubTab != 0) {
                                this.client.setScreen(new AimConfigScreen(this.parent, 0, 0));
                            }
                        }).dimensions(centerX, y, 64, 17).build());

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal(aimSubTab == 1 ? "§e[ Modes ]" : "Modes"),
                        btn -> {
                            if (this.client != null && aimSubTab != 1) {
                                this.client.setScreen(new AimConfigScreen(this.parent, 0, 1));
                            }
                        }).dimensions(centerX + 68, y, 64, 17).build());

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal(aimSubTab == 2 ? "§e[ Sorts ]" : "Sorts"),
                        btn -> {
                            if (this.client != null && aimSubTab != 2) {
                                this.client.setScreen(new AimConfigScreen(this.parent, 0, 2));
                            }
                        }).dimensions(centerX + 136, y, 64, 17).build());

                y += 20;
                if (aimSubTab == 0) {
                    this.addDrawableChild(ButtonWidget.builder(
                            Text.literal("Aim Assist: " + (cfg.enabled ? "ON" : "OFF")),
                            btn -> {
                                cfg.enabled = !cfg.enabled;
                                btn.setMessage(Text.literal("Aim Assist: " + (cfg.enabled ? "ON" : "OFF")));
                            }).dimensions(centerX, y, 200, 18).build());
                    y += step;

                    this.addDrawableChild(new SliderWidget(centerX, y, 200, 18,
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

                    this.addDrawableChild(new SliderWidget(centerX, y, 200, 18,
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

                    this.addDrawableChild(new SliderWidget(centerX, y, 200, 18,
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

                    String minDistText = Double.compare(cfg.minDistance, 0.001) != 1
                            ? "Min Distance: OFF"
                            : String.format("Min Distance: %.2f blocks", cfg.minDistance);
                    this.addDrawableChild(new SliderWidget(centerX, y, 200, 18,
                            Text.literal(minDistText), cfg.minDistance / 1.0) {
                        @Override
                        protected void updateMessage() {
                            setMessage(Text.literal(Double.compare(cfg.minDistance, 0.001) != 1
                                    ? "Min Distance: OFF"
                                    : String.format("Min Distance: %.2f blocks", cfg.minDistance)));
                        }

                        @Override
                        protected void applyValue() {
                            cfg.minDistance = Math.round(this.value * 20.0) / 20.0;
                        }
                    });
                    y += step;

                    this.addDrawableChild(new SliderWidget(centerX, y, 200, 18,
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

                    this.addDrawableChild(new SliderWidget(centerX, y, 200, 18,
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
                            Text.literal("Locate: " + formatLocate(cfg.locatePoint)),
                            btn -> {
                                AimConfig.LocatePoint[] vals = AimConfig.LocatePoint.values();
                                cfg.locatePoint = vals[(cfg.locatePoint.ordinal() + 1) % vals.length];
                                btn.setMessage(Text.literal("Locate: " + formatLocate(cfg.locatePoint)));
                            }).dimensions(centerX, y, 200, 18).build());
                    y += step + 2;
                } else if (aimSubTab == 1) {
                    int mStep = 18;
                    int btnH = 17;

                    this.addDrawableChild(ButtonWidget.builder(
                            Text.literal("Key Mode: " + formatActivation(cfg.activationMode)),
                            btn -> {
                                AimConfig.ActivationMode[] vals = AimConfig.ActivationMode.values();
                                cfg.activationMode = vals[(cfg.activationMode.ordinal() + 1) % vals.length];
                                if (this.client != null) {
                                    this.client.setScreen(new AimConfigScreen(this.parent, 0, 1));
                                }
                            }).dimensions(centerX, y, 200, btnH).build());
                    y += mStep;

                    if (cfg.activationMode == AimConfig.ActivationMode.TIMER) {
                        timerInput = new TextFieldWidget(this.textRenderer, centerX, y, 200, 16, Text.literal("Timer Seconds"));
                        timerInput.setMaxLength(5);
                        timerInput.setText(String.valueOf(cfg.timerSeconds));
                        timerInput.setChangedListener(text -> {
                            try {
                                String digits = text.replaceAll("[^0-9]", "");
                                if (!digits.isEmpty()) {
                                    int val = Integer.parseInt(digits);
                                    cfg.timerSeconds = Math.max(1, Math.min(86400, val));
                                }
                            } catch (NumberFormatException ignored) {
                            }
                        });
                        this.addDrawableChild(timerInput);
                        y += mStep;
                    }

                    this.addDrawableChild(ButtonWidget.builder(
                            Text.literal("Lock Mode: " + (cfg.lockMode ? "ON" : "OFF")),
                            btn -> {
                                cfg.lockMode = !cfg.lockMode;
                                if (!cfg.lockMode) {
                                    AimHelperClient.clearLockedTarget();
                                }
                                btn.setMessage(Text.literal("Lock Mode: " + (cfg.lockMode ? "ON" : "OFF")));
                            }).dimensions(centerX, y, 200, btnH).build());
                    y += mStep;

                    this.addDrawableChild(ButtonWidget.builder(
                            Text.literal("Mode: " + (cfg.mode == AimConfig.PrimaryMode.ALL ? "All" : "AD")),
                            btn -> {
                                cfg.mode = (cfg.mode == AimConfig.PrimaryMode.ALL)
                                        ? AimConfig.PrimaryMode.AD
                                        : AimConfig.PrimaryMode.ALL;
                                btn.setMessage(Text.literal("Mode: " + (cfg.mode == AimConfig.PrimaryMode.ALL ? "All" : "AD")));
                            }).dimensions(centerX, y, 200, btnH).build());
                    y += mStep;

                    this.addDrawableChild(ButtonWidget.builder(
                            Text.literal("Move Mode: " + (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE ? "Only When Move" : "Always")),
                            btn -> {
                                cfg.modeSecondary = (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE)
                                        ? AimConfig.SecondaryMode.ALWAYS
                                        : AimConfig.SecondaryMode.ONLY_WHEN_MOVE;
                                btn.setMessage(Text.literal("Move Mode: " + (cfg.modeSecondary == AimConfig.SecondaryMode.ONLY_WHEN_MOVE ? "Only When Move" : "Always")));
                            }).dimensions(centerX, y, 200, btnH).build());
                    y += mStep;

                    this.addDrawableChild(ButtonWidget.builder(
                            Text.literal("Stop When Use: " + (cfg.stopWhenUse ? "True" : "False")),
                            btn -> {
                                cfg.stopWhenUse = !cfg.stopWhenUse;
                                btn.setMessage(Text.literal("Stop When Use: " + (cfg.stopWhenUse ? "True" : "False")));
                            }).dimensions(centerX, y, 200, btnH).build());
                    y += mStep;

                    ButtonWidget elytraBtn = ButtonWidget.builder(
                            Text.literal(cfg.elytraAssist
                                    ? "§7Elytra: Disabled (ElytraAssist)"
                                    : "Elytra: " + (cfg.elytraEnabled ? "True" : "False")),
                            btn -> {
                                if (!cfg.elytraAssist) {
                                    cfg.elytraEnabled = !cfg.elytraEnabled;
                                    if (this.client != null) {
                                        this.client.setScreen(new AimConfigScreen(this.parent, 0, 1));
                                    }
                                }
                            }).dimensions(centerX, y, 200, btnH).build();
                    elytraBtn.active = !cfg.elytraAssist;
                    this.addDrawableChild(elytraBtn);
                    y += mStep;

                    if (!cfg.elytraAssist && cfg.elytraEnabled) {
                        this.addDrawableChild(ButtonWidget.builder(
                                Text.literal("Spear: " + (cfg.elytraSpear ? "True" : "False")),
                                btn -> {
                                    cfg.elytraSpear = !cfg.elytraSpear;
                                    btn.setMessage(Text.literal("Spear: " + (cfg.elytraSpear ? "True" : "False")));
                                }).dimensions(centerX, y, 98, btnH).build());

                        this.addDrawableChild(ButtonWidget.builder(
                                Text.literal("Mace: " + (cfg.elytraMace ? "True" : "False")),
                                btn -> {
                                    cfg.elytraMace = !cfg.elytraMace;
                                    btn.setMessage(Text.literal("Mace: " + (cfg.elytraMace ? "True" : "False")));
                                }).dimensions(centerX + 102, y, 98, btnH).build());
                        y += mStep;

                        this.addDrawableChild(new SliderWidget(centerX, y, 200, btnH,
                                Text.literal(String.format("Elytra Range: %.1fm", cfg.elytraRange)), cfg.elytraRange / 36.0) {
                            @Override
                            protected void updateMessage() {
                                setMessage(Text.literal(String.format("Elytra Range: %.1fm", cfg.elytraRange)));
                            }

                            @Override
                            protected void applyValue() {
                                cfg.elytraRange = Math.round(this.value * 360.0) / 10.0;
                            }
                        });
                        y += mStep;
                    }

                    this.addDrawableChild(ButtonWidget.builder(
                            Text.literal("ElytraAssist: " + (cfg.elytraAssist ? "True" : "False")),
                            btn -> {
                                cfg.elytraAssist = !cfg.elytraAssist;
                                if (this.client != null) {
                                    this.client.setScreen(new AimConfigScreen(this.parent, 0, 1));
                                }
                            }).dimensions(centerX, y, 200, btnH).build());
                    y += mStep;

                    if (cfg.elytraAssist) {
                        this.addDrawableChild(new SliderWidget(centerX, y, 200, btnH,
                                Text.literal(String.format("ElytraAssist Range: %.1fm", cfg.elytraAssistRange)), cfg.elytraAssistRange / 36.0) {
                            @Override
                            protected void updateMessage() {
                                setMessage(Text.literal(String.format("ElytraAssist Range: %.1fm", cfg.elytraAssistRange)));
                            }

                            @Override
                            protected void applyValue() {
                                cfg.elytraAssistRange = Math.round(this.value * 360.0) / 10.0;
                            }
                        });
                        y += mStep;
                    }
                } else {
                    this.addDrawableChild(ButtonWidget.builder(
                            Text.literal("Creative/Spectator: " + (cfg.ignoreCreativeSpectator ? "True" : "False")),
                            btn -> {
                                cfg.ignoreCreativeSpectator = !cfg.ignoreCreativeSpectator;
                                btn.setMessage(Text.literal("Creative/Spectator: " + (cfg.ignoreCreativeSpectator ? "True" : "False")));
                            }).dimensions(centerX, y, 200, 18).build());
                    y += step;

                    this.addDrawableChild(ButtonWidget.builder(
                            Text.literal("Sleeping: " + (cfg.ignoreSleeping ? "True" : "False")),
                            btn -> {
                                cfg.ignoreSleeping = !cfg.ignoreSleeping;
                                btn.setMessage(Text.literal("Sleeping: " + (cfg.ignoreSleeping ? "True" : "False")));
                            }).dimensions(centerX, y, 200, 18).build());
                    y += step;

                    this.addDrawableChild(ButtonWidget.builder(
                            Text.literal("Non-AI: " + (cfg.ignoreNonAI ? "True" : "False")),
                            btn -> {
                                cfg.ignoreNonAI = !cfg.ignoreNonAI;
                                btn.setMessage(Text.literal("Non-AI: " + (cfg.ignoreNonAI ? "True" : "False")));
                            }).dimensions(centerX, y, 200, 18).build());
                    y += step;

                    this.addDrawableChild(ButtonWidget.builder(
                            Text.literal("Mobs: " + (cfg.ignoreMobs ? "True" : "False")),
                            btn -> {
                                cfg.ignoreMobs = !cfg.ignoreMobs;
                                btn.setMessage(Text.literal("Mobs: " + (cfg.ignoreMobs ? "True" : "False")));
                            }).dimensions(centerX, y, 200, 18).build());
                    y += step;

                    this.addDrawableChild(ButtonWidget.builder(
                            Text.literal("Hostiles: " + (cfg.ignoreHostiles ? "True" : "False")),
                            btn -> {
                                cfg.ignoreHostiles = !cfg.ignoreHostiles;
                                btn.setMessage(Text.literal("Hostiles: " + (cfg.ignoreHostiles ? "True" : "False")));
                            }).dimensions(centerX, y, 200, 18).build());
                    y += step;

                    this.addDrawableChild(ButtonWidget.builder(
                            Text.literal("Mannequin: " + (cfg.ignoreMannequin ? "True" : "False")),
                            btn -> {
                                cfg.ignoreMannequin = !cfg.ignoreMannequin;
                                btn.setMessage(Text.literal("Mannequin: " + (cfg.ignoreMannequin ? "True" : "False")));
                            }).dimensions(centerX, y, 200, 18).build());
                    y += step + 2;
                }
            } else {
                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Auto Mace Block: " + (cfg.autoMaceBlock ? "ON" : "OFF")),
                        btn -> {
                            cfg.autoMaceBlock = !cfg.autoMaceBlock;
                            btn.setMessage(Text.literal("Auto Mace Block: " + (cfg.autoMaceBlock ? "ON" : "OFF")));
                        }).dimensions(centerX, y, 200, 18).build());
                y += step;

                this.addDrawableChild(new SliderWidget(centerX, y, 200, 18,
                        Text.literal(String.format("Detect Range: %.1f blocks", cfg.maceDetectRange)), (cfg.maceDetectRange - 3.0) / 13.0) {
                    @Override
                    protected void updateMessage() {
                        setMessage(Text.literal(String.format("Detect Range: %.1f blocks", cfg.maceDetectRange)));
                    }

                    @Override
                    protected void applyValue() {
                        cfg.maceDetectRange = 3.0 + Math.round(this.value * 130.0) / 10.0;
                    }
                });
                y += step;

                this.addDrawableChild(new SliderWidget(centerX, y, 200, 18,
                        Text.literal("Raise Timing: " + cfg.maceRaiseTicks + " ticks"), (cfg.maceRaiseTicks - 4) / 16.0) {
                    @Override
                    protected void updateMessage() {
                        setMessage(Text.literal("Raise Timing: " + cfg.maceRaiseTicks + " ticks"));
                    }

                    @Override
                    protected void applyValue() {
                        cfg.maceRaiseTicks = 4 + (int) Math.round(this.value * 16.0);
                    }
                });
                y += step;

                this.addDrawableChild(ButtonWidget.builder(
                        Text.literal("Swap Back After Block: " + (cfg.maceSwapBack ? "True" : "False")),
                        btn -> {
                            cfg.maceSwapBack = !cfg.maceSwapBack;
                            btn.setMessage(Text.literal("Swap Back After Block: " + (cfg.maceSwapBack ? "True" : "False")));
                        }).dimensions(centerX, y, 200, 18).build());
                y += step + 4;
            }

            this.addDrawableChild(ButtonWidget.builder(
                    Text.literal("Save & Close"),
                    btn -> {
                        AimConfig.save();
                        if (this.client != null) {
                            this.client.setScreen(this.parent);
                        }
                    }).dimensions(centerX, y, 200, 18).build());
        }

        private static String formatActivation(AimConfig.ActivationMode mode) {
            return switch (mode) {
                case TOGGLE -> "Toggle";
                case HOLD -> "Hold";
                case TIMER -> "Timer";
            };
        }

        private static String formatLocate(AimConfig.LocatePoint point) {
            return switch (point) {
                case NEAREST_POINT -> "Nearest Point";
                case MIDDLE -> "Middle";
                case HEAD -> "Head";
                case LEGS -> "Legs";
            };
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
