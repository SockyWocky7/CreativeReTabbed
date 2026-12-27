package com.sockywocky.creativeretabbed.client;

import com.sockywocky.creativeretabbed.Config;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.FastColor;
import net.minecraft.util.Mth;

final class ThankYouPanel {

    // Colors
    private static final int FILL = 0xF0130B0C;
    private static final int HEART = 0x38000000;
    private static final int EDGE_TOP = 0xFF8C2620;
    private static final int EDGE_BOTTOM = 0xFF661B17;
    private static final int SHINE = 0xFFFF9488;

    private static final long SHINE_DELAY_MS = 300;
    private static final long SHINE_PASS_MS = 4_500;
    private static final long SHINE_REST_MS = 2_000;

    static final int COLUMN = 20;
    static final int ROW = 14;
    private static final float DRIFT_PER_SECOND = 5f;

    // Construction
    private ThankYouPanel() {}

    // Rendering
    static void render(GuiGraphics g, int x, int y, int width, int height, long age) {
        boolean moving = Config.ANIM_ENABLED.get();
        GlassDropdown.backing(g, x, y, width, height, FILL);
        hearts(g, x + 1, y + 1, width - 2, height - 2, moving ? age : 0L);
        float pass = moving ? shinePass(age) : 0.5f;
        GlassDropdown.edge(g, x, y, width, height, (px, py) -> {
            int color = FastColor.ARGB32.lerp((py - y) / (float) height, EDGE_TOP, EDGE_BOTTOM);
            float along = (px - x + py - y) / (float) (width + height);
            return FastColor.ARGB32.lerp(GlassDropdown.bandAt(along, pass), color, SHINE);
        });
    }

    private static void hearts(GuiGraphics g, int x, int y, int width, int height, long time) {
        g.enableScissor(x, y, x + width, y + height);
        g.pose().pushPose();
        float scale = (float) Minecraft.getInstance().getWindow().getGuiScale();
        g.pose().translate(-snap(drift(time, COLUMN), scale), -snap(drift(time, ROW * 2), scale), 0f);
        g.drawManaged(() -> {
            for (int row = 0; row * ROW < height + ROW * 2; row++) {
                int shift = row % 2 == 0 ? 0 : COLUMN / 2;
                for (int left = shift; left < width + COLUMN; left += COLUMN) {
                    ToolGlyph.HEALTH_HEART.draw(g, x + left, y + row * ROW, HEART, false);
                }
            }
        });
        g.pose().popPose();
        g.disableScissor();
    }

    // Motion
    static float shinePass(long age) {
        return Math.floorMod(age - SHINE_DELAY_MS, SHINE_PASS_MS + SHINE_REST_MS) / (float) SHINE_PASS_MS;
    }

    static float drift(long time, int period) {
        return Mth.positiveModulo(time / 1000f * DRIFT_PER_SECOND, (float) period);
    }

    static float snap(float value, float scale) {
        return Math.round(value * scale) / scale;
    }
}
