package com.sockywocky.creativeretabbed.client;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.neoforged.fml.ModList;

import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.ReTabbed;
import com.sockywocky.creativeretabbed.mixin.SoundEngineAccessor;
import com.sockywocky.creativeretabbed.mixin.SoundManagerAccessor;

public final class MusicNotificationSupport {

    // Constants
    public static final String MOD_ID = "musicnotification";

    // State
    private static Boolean present;
    private static boolean broken;
    private static boolean resumeBroken;
    private static boolean coverBroken;

    // Construction
    private MusicNotificationSupport() {}

    // Availability
    public static boolean isLoaded() {
        if (present == null) {
            present = ModList.get().isLoaded(MOD_ID);
        }
        return present;
    }

    static boolean available() {
        return isLoaded() && !broken;
    }

    static boolean showButton() {
        return available() && Config.musicButton();
    }

    // Track lists
    static List<MusicTrack> library() {
        if (!available()) {
            return List.of();
        }
        try {
            List<MusicTrack> out = MusicNotificationBridge.library();
            out.sort(Comparator.comparing((MusicTrack t) -> t.title().getString().toLowerCase(Locale.ROOT))
                    .thenComparing(t -> t.author().getString().toLowerCase(Locale.ROOT)));
            return out;
        } catch (Throwable t) {
            fail("read its track list", t);
            return List.of();
        }
    }

    static List<MusicTrack> history() {
        if (!available()) {
            return List.of();
        }
        try {
            return MusicNotificationBridge.history();
        } catch (Throwable t) {
            fail("read its play history", t);
            return List.of();
        }
    }

    // Playback
    static void clearHistory() {
        if (!available()) {
            return;
        }
        try {
            MusicNotificationBridge.clearHistory();
        } catch (Throwable t) {
            fail("clear its play history", t);
        }
    }

    static void play(MusicTrack track) {
        if (!available() || track == null) {
            return;
        }
        try {
            MusicNotificationBridge.play(track);
        } catch (Throwable t) {
            fail("play a track", t);
        }
    }

    static void stop() {
        if (!available()) {
            return;
        }
        try {
            MusicNotificationBridge.stop();
        } catch (Throwable t) {
            fail("stop the music", t);
        }
    }

    // Volume and status
    static boolean muted() {
        if (!available()) {
            return false;
        }
        try {
            return MusicNotificationBridge.muted();
        } catch (Throwable t) {
            fail("read the volume", t);
            return false;
        }
    }

    static ResourceLocation playing() {
        if (!available()) {
            return null;
        }
        try {
            return MusicNotificationBridge.playing();
        } catch (Throwable t) {
            fail("tell what is playing", t);
            return null;
        }
    }

    static boolean anyPlaying() {
        return playing() != null;
    }

    // Cover art
    static void drawCover(GuiGraphics g, MusicTrack track, int x, int y, int size) {
        if (!available() || coverBroken) {
            return;
        }
        try {
            MusicNotificationBridge.drawCover(g, track, x, y, size);
        } catch (Throwable t) {
            coverBroken = true;
            ReTabbed.LOGGER.warn("[CRT] could not draw a Music Notification album cover; covers are "
                    + "hidden for the rest of this session", t);
        }
    }

    // Keeping music audible in menus
    public static void keepAudible() {
        Minecraft mc = Minecraft.getInstance();
        if (resumeBroken || !available() || !mc.isPaused() || !MenuSkin.ownScreen(mc.screen)) {
            return;
        }
        try {
            SoundEngineAccessor engine = (SoundEngineAccessor) ((SoundManagerAccessor) mc.getSoundManager())
                    .creativeretabbed$soundEngine();
            for (SoundInstance instance : List.copyOf(engine.creativeretabbed$instanceBySource()
                    .get(SoundSource.MUSIC))) {
                ChannelAccess.ChannelHandle handle = engine.creativeretabbed$instanceToChannel().get(instance);
                if (handle != null) {
                    handle.execute(channel -> channel.unpause());
                }
            }
        } catch (Throwable t) {
            resumeBroken = true;
            ReTabbed.LOGGER.warn("[CRT] could not keep music playing behind a paused menu", t);
        }
    }

    // Helpers
    private static void fail(String what, Throwable t) {
        if (broken) {
            return;
        }
        broken = true;
        ReTabbed.LOGGER.warn("[CRT] Music Notification is installed but could not {}; its API looks "
                + "different from the one this mod was built against, so the music button is hidden", what, t);
    }
}
