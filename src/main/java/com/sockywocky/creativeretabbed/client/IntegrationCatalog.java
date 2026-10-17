package com.sockywocky.creativeretabbed.client;

import java.util.List;

import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModList;

public final class IntegrationCatalog {

    // Entry record
    public record Entry(String modId, String name, String descriptionKey, String modrinth, String curseforge,
            boolean required) {

        public boolean installed() {
            return ModList.get().isLoaded(modId);
        }

        public Component description() {
            return Component.translatable(descriptionKey);
        }
    }

    // Entries
    private static final List<Entry> ENTRIES = List.of(
            new Entry("fancytabsections", "Fancy Tab Sections",
                    "creativeretabbed.integrations.fancytabsections",
                    "https://modrinth.com/mod/fancytabsections",
                    "https://www.curseforge.com/minecraft/mc-mods/fancy-tab-sections", true),
            new Entry("create", "Create",
                    "creativeretabbed.integrations.create",
                    "https://modrinth.com/mod/create",
                    "https://www.curseforge.com/minecraft/mc-mods/create", true),
            new Entry("kubejs", "KubeJS",
                    "creativeretabbed.integrations.kubejs",
                    "https://modrinth.com/mod/kubejs",
                    "https://www.curseforge.com/minecraft/mc-mods/kubejs", false),
            new Entry(MusicNotificationSupport.MOD_ID, "Music Notification",
                    "creativeretabbed.integrations.musicNotification",
                    "https://modrinth.com/mod/music-notification",
                    "https://www.curseforge.com/minecraft/mc-mods/music-notification", false),
            new Entry("simulated", "Create Simulated",
                    "creativeretabbed.integrations.simulated",
                    "https://modrinth.com/mod/create-aeronautics",
                    "https://www.curseforge.com/minecraft/mc-mods/create-aeronautics", false));

    // Construction
    private IntegrationCatalog() {}

    // Queries
    public static List<Entry> entries() {
        return ENTRIES;
    }

    public static int installedCount() {
        int n = 0;
        for (Entry entry : ENTRIES) {
            if (entry.installed()) {
                n++;
            }
        }
        return n;
    }
}
