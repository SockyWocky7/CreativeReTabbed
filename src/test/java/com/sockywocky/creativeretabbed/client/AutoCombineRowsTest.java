package com.sockywocky.creativeretabbed.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.network.chat.Component;
import net.neoforged.fml.config.ConfigTracker;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLPaths;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AutoCombineRowsTest {
    private static final AutoCombineRows.Row HUB = row("hub", false, "oritech:main", null);
    private static final AutoCombineRows.Row PICKER =
            row("pick", false, "oritech:main", List.of("oritech:main", "oritech:machines"));

    @TempDir
    static Path gameDir;

    private ConfigTracker tracker;

    @BeforeEach
    void loadConfig() {
        FMLPaths.loadAbsolutePaths(gameDir);
        tracker = PresetsTest.loadConfig();
        Config.resetAllToDefault();
    }

    @AfterEach
    void unloadConfig() {
        tracker.unloadConfigs(ModConfig.Type.SERVER);
    }

    @Test
    void everyKindOfRowChangesTheSavedChoices() {
        List<Object> before = AutoCombineRows.savedChoices();

        HUB.toggle();
        assertNotEquals(before, AutoCombineRows.savedChoices());
        HUB.toggle();
        assertEquals(before, AutoCombineRows.savedChoices());

        PICKER.pick("oritech:machines");
        assertNotEquals(before, AutoCombineRows.savedChoices());
        PICKER.pick("oritech:main");
        assertEquals(before, AutoCombineRows.savedChoices());

        Config.FORCE_EXCLUDE.set(List.of("oritech:machines"));
        assertNotEquals(before, AutoCombineRows.savedChoices());
    }

    @Test
    void resetRestoresHubSwitchesAndPickers() {
        HUB.toggle();
        PICKER.pick("oritech:machines");
        assertFalse(HUB.isDefault());
        assertFalse(PICKER.isDefault());

        AutoCombineRows.reset(List.of(HUB, PICKER));

        assertTrue(HUB.isDefault());
        assertTrue(PICKER.isDefault());
    }

    private static AutoCombineRows.Row row(String key, boolean member, String tab, List<String> choices) {
        return new AutoCombineRows.Row(key, Component.empty(), Component.empty(), Component.empty(), 0,
                member, "oritech", tab, "", choices);
    }
}
