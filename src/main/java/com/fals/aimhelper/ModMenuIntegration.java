package com.fals.aimhelper;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;

public class ModMenuIntegration implements ModMenuApi {

    public static Screen createConfigScreen(Screen parent) {
        AimConfig cfg = AimConfig.INSTANCE;

        ConfigBuilder builder = ConfigBuilder.create()
                .setParentScreen(parent)
                .setTitle(Text.literal("AimHelper Settings"));

        builder.setSavingRunnable(AimConfig::save);

        ConfigCategory general = builder.getOrCreateCategory(Text.literal("General"));
        ConfigEntryBuilder entryBuilder = builder.entryBuilder();

        general.addEntry(entryBuilder.startBooleanToggle(Text.literal("Enabled"), cfg.enabled)
                .setDefaultValue(true)
                .setSaveConsumer(val -> cfg.enabled = val)
                .build());

        general.addEntry(entryBuilder.startIntSlider(Text.literal("FOV (0 - 360°)"), cfg.fov, 0, 360)
                .setDefaultValue(60)
                .setSaveConsumer(val -> cfg.fov = val)
                .build());

        general.addEntry(entryBuilder.startIntSlider(Text.literal("Speed (20 - 3600°/s)"), cfg.speed, 20, 3600)
                .setDefaultValue(360)
                .setSaveConsumer(val -> cfg.speed = val)
                .build());

        general.addEntry(entryBuilder.startDoubleField(Text.literal("Distance (0 - 36 blocks)"), cfg.distance)
                .setMin(0.0)
                .setMax(36.0)
                .setDefaultValue(4.5)
                .setSaveConsumer(val -> cfg.distance = Math.max(0.0, Math.min(36.0, val)))
                .build());

        general.addEntry(entryBuilder.startEnumSelector(Text.literal("Mode"), AimConfig.PrimaryMode.class, cfg.mode)
                .setDefaultValue(AimConfig.PrimaryMode.ALL)
                .setEnumNameProvider(e -> Text.literal(e == AimConfig.PrimaryMode.ALL ? "All" : "WS"))
                .setSaveConsumer(val -> cfg.mode = val)
                .build());

        general.addEntry(entryBuilder.startEnumSelector(Text.literal("Mode Secondary"), AimConfig.SecondaryMode.class, cfg.modeSecondary)
                .setDefaultValue(AimConfig.SecondaryMode.ALWAYS)
                .setEnumNameProvider(e -> Text.literal(e == AimConfig.SecondaryMode.ONLY_WHEN_MOVE ? "Only When Move" : "Always"))
                .setSaveConsumer(val -> cfg.modeSecondary = val)
                .build());

        general.addEntry(entryBuilder.startBooleanToggle(Text.literal("Stop When Use"), cfg.stopWhenUse)
                .setDefaultValue(true)
                .setTooltip(Text.literal("True: Stops when using items or gliding with Elytra, EXCEPT Shield and Spear/Trident. False: Always aims."))
                .setSaveConsumer(val -> cfg.stopWhenUse = val)
                .build());

        return builder.build();
    }

    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return ModMenuIntegration::createConfigScreen;
    }
}
