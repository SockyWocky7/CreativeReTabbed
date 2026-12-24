package com.sockywocky.creativeretabbed.client;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;

enum MenuSection {
    BLUE(0f, 1f, 1f),
    DARK_BLUE(16f, 1.15f, 0.82f),
    LIGHT_BLUE(-4f, 0.6f, 1.18f),
    CYAN(-20f, 1f, 1.04f);

    // Constants
    private static final String OWN_PACKAGE = "com.sockywocky.creativeretabbed.";

    final AccentFade.Shade shade;

    private static MenuSection last = BLUE;
    private static final AccentFade FADE = new AccentFade();

    MenuSection(float hue, float saturation, float value) {
        this.shade = new AccentFade.Shade(hue, saturation, value);
    }

    static AccentFade.Shade shown() {
        return FADE.toward(current().shade, Util.getMillis(), Config.animOn(Config.ANIM_MENU_SLIDE));
    }

    private static MenuSection current() {
        Screen screen = Minecraft.getInstance().screen;
        if (screen == null || !screen.getClass().getName().startsWith(OWN_PACKAGE)) {
            return BLUE;
        }
        last = switch (screen) {
            case SectionColorsScreen menu -> menu.editingBanner() ? CYAN : BLUE;
            case TabStudioScreen s -> BLUE;
            case AllSettingsScreen s -> BLUE;
            case AccentColorScreen s -> BLUE;
            case AddSectionScreen s -> BLUE;
            case PresetsScreen s -> BLUE;
            case TabArrangerScreen s -> DARK_BLUE;
            case TabEditorScreen s -> LIGHT_BLUE;
            case ItemPickerScreen s -> LIGHT_BLUE;
            case ColorEditorScreen s -> CYAN;
            case BannerAssignmentScreen s -> CYAN;
            case BannerPoolEditScreen s -> CYAN;
            case TextBannerCreditsScreen s -> CYAN;
            default -> last;
        };
        return last;
    }

    static MenuSection of(Config.Tour tour) {
        return switch (tour) {
            case MENU, STUDIO, ADD_SECTION -> BLUE;
            case ARRANGER -> DARK_BLUE;
            case EDITOR -> LIGHT_BLUE;
            case BANNER, BANNER_IMAGE, BANNER_COLOR -> CYAN;
        };
    }
}
