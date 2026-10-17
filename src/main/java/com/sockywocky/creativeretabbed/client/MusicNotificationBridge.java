package com.sockywocky.creativeretabbed.client;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;

import com.sockywocky.creativeretabbed.mixin.MusicManagerAccessor;

import net.kosmo.music.Helper;
import net.kosmo.music.MusicNotificationClient;
import net.kosmo.music.TrackHistory;
import net.kosmo.music.resource.AlbumCover;
import net.kosmo.music.resource.TrackData;
import net.kosmo.music.resource.TrackDataManager;

final class MusicNotificationBridge {

    // Construction
    private MusicNotificationBridge() {}

    // Track lists
    static List<MusicTrack> library() {
        List<MusicTrack> out = new ArrayList<>();
        for (TrackData track : TrackDataManager.getInstance().tracks.values()) {
            out.add(wrap(track));
        }
        return out;
    }

    static List<MusicTrack> history() {
        List<MusicTrack> out = new ArrayList<>();
        for (TrackData track : TrackHistory.getInstance().getHistory()) {
            out.add(wrap(track));
        }
        return out;
    }

    // Playback
    static void clearHistory() {
        TrackHistory.getInstance().clear();
    }

    static void play(MusicTrack track) {
        Helper.playTrackData(Minecraft.getInstance(), (TrackData) track.handle());
    }

    static void stop() {
        Minecraft.getInstance().getSoundManager().stop(null, SoundSource.MUSIC);
        MusicNotificationClient.currentlyPlaying = null;
    }

    static boolean muted() {
        return Helper.isVolumeZero();
    }

    // Now playing
    static ResourceLocation playing() {
        Minecraft mc = Minecraft.getInstance();
        SoundInstance current = MusicNotificationClient.currentlyPlaying;
        if (current == null || !mc.getSoundManager().isActive(current)) {
            current = ((MusicManagerAccessor) mc.getMusicManager()).creativeretabbed$currentMusic();
        }
        if (current == null || !mc.getSoundManager().isActive(current)) {
            return null;
        }
        Sound sound = current.getSound();
        return sound == null ? null : sound.getLocation();
    }

    // Cover art
    static void drawCover(GuiGraphics g, MusicTrack track, int x, int y, int size) {
        AlbumCover cover = ((TrackData) track.handle()).getAlbumCover();
        int nativeSize = Math.max(1, Math.max(cover.getWidth(), cover.getHeight()));
        if (nativeSize <= size) {
            cover.drawCover(g, x + (size - cover.getWidth()) / 2, y + (size - cover.getHeight()) / 2);
            return;
        }
        float scale = size / (float) nativeSize;
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1f);
        cover.drawCover(g, 0, 0);
        g.pose().popPose();
    }

    // Helpers
    private static MusicTrack wrap(TrackData track) {
        return new MusicTrack(track, track.key(), track.title(), track.author(), track.album().orElse(null));
    }
}
