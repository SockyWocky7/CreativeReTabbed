package com.sockywocky.creativeretabbed.client.nativesections;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ConfigMigration;
import com.sockywocky.creativeretabbed.GuardLog;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.client.BannerTextures;
import com.sockywocky.creativeretabbed.client.ColorSpec;
import com.sockywocky.creativeretabbed.nativesections.DeclaredLook;
import com.sockywocky.creativeretabbed.nativesections.NativeSeedCleanup;

import net.minecraft.resources.ResourceLocation;

public final class NativeSeedMigration {

    // State
    private static final Set<String> STORES = Set.of("textColors", "textSecondaryColors", "textSplits",
            "titleTextShadowSections", "textBoxSections", "boxColors", "boxDarkens", "boxOpacities", "banners",
            "extraBannerPool", "sectionNames");

    private static boolean done = false;

    // Construction
    private NativeSeedMigration() {}

    // Migration
    public static void runOnce() {
        if (done) {
            return;
        }
        done = true;
        List<String> ids = ConfigMigration.readNativeSeedStash();
        if (ids == null) {
            return;
        }
        try {
            List<NativeSeedCleanup.Entry> seeded = new ArrayList<>();
            int withLook = 0;
            for (String raw : ids) {
                ResourceLocation id = ResourceLocation.tryParse(raw);
                DeclaredLook look = id == null ? null : NativeRegistry.lookFor(id);
                if (look != null) {
                    withLook++;
                    seededEntries(id.toString(), look, seeded);
                }
            }
            if (withLook == 0 && !ids.isEmpty()) {
                return;
            }
            List<NativeSeedCleanup.Entry> stored = Config.storedSectionEntries(STORES);
            int entries = Config.removeSectionEntries(NativeSeedCleanup.toDrop(stored, seeded));
            int animations = Config.removeAnimationEntries(NativeSeedCleanup::isNativeAnimationKey);
            ConfigMigration.clearNativeSeedStash();
            NativeRegistry.invalidateLooks();
            if (entries > 0 || animations > 0) {
                ReTabbed.LOGGER.info("[CRT] native sections now take their look live from their own mod;"
                        + " removed {} copied setting(s) and {} animation override(s) from {} of {} section(s)",
                        entries, animations, withLook, ids.size());
            }
        } catch (Throwable t) {
            GuardLog.report("migrating the copied looks of mod-drawn sections failed; they keep their stored look", t);
        }
    }

    // Helpers
    private static void seededEntries(String id, DeclaredLook look, List<NativeSeedCleanup.Entry> out) {
        if (look.textColor() != null) {
            out.add(entry("textColors", id, Config.formatColorSpec(ColorSpec.solid(look.textColor()), false)));
        }
        if (look.textSecondaryColor() != null) {
            out.add(entry("textSecondaryColors", id,
                    Config.formatColorSpec(ColorSpec.solid(look.textSecondaryColor()), false)));
        }
        if (look.twoToneSplit() != null) {
            out.add(entry("textSplits", id, String.valueOf(look.twoToneSplit())));
        }
        if (look.textShadow() != null) {
            out.add(entry("titleTextShadowSections", id, String.valueOf(look.textShadow())));
        }
        if (look.boxColor() != null) {
            boolean visible = (look.boxColor() >>> 24) != 0;
            out.add(entry("textBoxSections", id, String.valueOf(visible)));
            if (visible) {
                out.add(entry("boxColors", id, Config.formatHex(look.boxColor())));
                out.add(entry("boxDarkens", id, String.valueOf(0f)));
                out.add(entry("boxOpacities", id, String.valueOf(1f)));
            }
        }
        if (look.bannerRef() != null) {
            out.add(entry("banners", id, look.bannerRef()));
            out.add(entry("extraBannerPool", id, look.bannerRef()));
            if (BannerTextures.isShippedRef(look.bannerRef()) && look.title() != null
                    && look.title().getString().isEmpty()) {
                out.add(entry("sectionNames", id, ""));
            }
        }
    }

    private static NativeSeedCleanup.Entry entry(String store, String id, String value) {
        return new NativeSeedCleanup.Entry(store, id, value);
    }
}
