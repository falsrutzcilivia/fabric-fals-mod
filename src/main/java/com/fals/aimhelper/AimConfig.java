package com.fals.aimhelper;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;

public class AimConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final File CONFIG_FILE = new File(FabricLoader.getInstance().getConfigDir().toFile(), "aimhelper.json");

    public static AimConfig INSTANCE = new AimConfig();

    // === TAB 1: AIM ASSIST ===
    public boolean enabled = true;
    public ActivationMode activationMode = ActivationMode.TOGGLE;
    public int fov = 90;                      // 0 - 360°
    public int speed = 480;                   // 20 - 3600°/s
    public int refreshRate = 120;             // 20 - 3600 Hz
    public double minDistance = 0.0;          // 0.0 (OFF) - 1.0 blocks
    public double distance = 4.5;             // 0.0 - 36.0 blocks
    public int mouseResistance = 30;          // 0 - 100%
    public PrimaryMode mode = PrimaryMode.ALL;
    public SecondaryMode modeSecondary = SecondaryMode.ALWAYS;
    public boolean stopWhenUse = true;
    public boolean elytraSpear = true;

    // Sorts (True = Will NOT aim / Ignore, False = Will aim)
    public boolean ignoreCreativeSpectator = true;
    public boolean ignoreSleeping = true;
    public boolean ignoreNonAI = true;
    public boolean ignoreMobs = false;
    public boolean ignoreHostiles = false;

    // === TAB 2: MACE SHIELD ===
    public boolean autoMaceBlock = false;
    public double maceDetectRange = 7.5;      // 3.0 - 16.0 blocks
    public int maceImpactTicks = 8;           // 4 - 20 ticks before impact
    public boolean maceSwapBack = true;       // Restore previous hotbar slot after blocking

    public enum ActivationMode {
        TOGGLE,
        HOLD
    }

    public enum PrimaryMode {
        ALL,
        AD
    }

    public enum SecondaryMode {
        ONLY_WHEN_MOVE,
        ALWAYS
    }

    public static void load() {
        if (CONFIG_FILE.exists()) {
            try (FileReader reader = new FileReader(CONFIG_FILE)) {
                AimConfig loaded = GSON.fromJson(reader, AimConfig.class);
                if (loaded != null) {
                    if (loaded.mode == null) loaded.mode = PrimaryMode.ALL;
                    if (loaded.modeSecondary == null) loaded.modeSecondary = SecondaryMode.ALWAYS;
                    if (loaded.activationMode == null) loaded.activationMode = ActivationMode.TOGGLE;
                    if (loaded.maceDetectRange < 3.0) loaded.maceDetectRange = 7.5;
                    if (loaded.maceImpactTicks < 4) loaded.maceImpactTicks = 8;
                    INSTANCE = loaded;
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
        } else {
            save();
        }
    }

    public static void save() {
        try (FileWriter writer = new FileWriter(CONFIG_FILE)) {
            GSON.toJson(INSTANCE, writer);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
