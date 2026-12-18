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

    public boolean enabled = true;
    public int fov = 60;                  // 0 - 360°
    public int speed = 360;               // 20 - 3600°/s
    public double distance = 4.5;         // 0.0 - 36.0 blocks
    public PrimaryMode mode = PrimaryMode.ALL;
    public SecondaryMode modeSecondary = SecondaryMode.ALWAYS;
    public boolean stopWhenUse = true;

    public enum PrimaryMode {
        ALL,
        WS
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

