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

    // Aim Assist - General
    public boolean enabled = true;
    public ActivationMode activationMode = ActivationMode.TOGGLE;
    public int timerSeconds = 30;             // 1 - 86400 seconds
    public boolean lockMode = false;
    public LocatePoint locatePoint = LocatePoint.NEAREST_POINT;

    public int fov = 90;                      // 0 - 360°
    public int speed = 480;                   // 20 - 3600°/s
    public int refreshRate = 240;             // 20 - 3600 Hz
    public double minDistance = 0.0;          // 0.0 - 1.0 blocks
    public double distance = 4.5;             // 0.0 - 36.0 blocks
    public int mouseResistance = 30;          // 0 - 100%

    // Aim Assist - Modes
    public PrimaryMode mode = PrimaryMode.ALL;
    public SecondaryMode modeSecondary = SecondaryMode.ALWAYS;
    public boolean stopWhenUse = true;

    // Elytra & ElytraAssist
    public boolean elytraEnabled = false;
    public boolean elytraSpear = true;
    public boolean elytraMace = true;
    public double elytraRange = 16.0;         // 0.0 - 36.0 blocks

    public boolean elytraAssist = false;
    public double elytraAssistRange = 16.0;   // 0.0 - 36.0 blocks

    // Aim Assist - Sorts (True = Ignore / Will NOT aim, False = Will aim)
    public boolean ignoreCreativeSpectator = true;
    public boolean ignoreSleeping = true;
    public boolean ignoreNonAI = true;
    public boolean ignoreMobs = false;
    public boolean ignoreHostiles = false;
    public boolean ignoreMannequin = false;

    // Mace Shield Tab
    public boolean autoMaceBlock = false;
    public double maceDetectRange = 7.5;
    public int maceRaiseTicks = 8;
    public boolean maceSwapBack = true;

    public enum ActivationMode {
        TOGGLE,
        HOLD,
        TIMER
    }

    public enum LocatePoint {
        NEAREST_POINT,
        MIDDLE,
        HEAD,
        LEGS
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
                    if (loaded.activationMode == null) loaded.activationMode = ActivationMode.TOGGLE;
                    if (loaded.locatePoint == null) loaded.locatePoint = LocatePoint.NEAREST_POINT;
                    if (loaded.mode == null) loaded.mode = PrimaryMode.ALL;
                    if (loaded.modeSecondary == null) loaded.modeSecondary = SecondaryMode.ALWAYS;
                    if (loaded.timerSeconds < 1) loaded.timerSeconds = 30;
                    if (loaded.timerSeconds > 86400) loaded.timerSeconds = 86400;
                    if (loaded.refreshRate < 20) loaded.refreshRate = 20;
                    if (loaded.refreshRate > 3600) loaded.refreshRate = 3600;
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
