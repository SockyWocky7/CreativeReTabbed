package com.sockywocky.creativeretabbed.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import com.mojang.math.Axis;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

final class ItemShake {

    record Home(Object key, ItemStack stack, float x, float y) {}

    record Pane(List<Home> homes, int left, int top, int right, int bottom) {}

    private static final int SWING = 40;
    private static final int REVERSALS = 22;
    private static final long WINDOW_MS = 3000;

    // Physics, in GUI pixels and seconds
    static final float STEP = 1f / 120f;
    private static final float GRAVITY = 700f;
    private static final float RADIUS = 6.5f;
    private static final float REACH = 7f;
    private static final int ITERATIONS = 3;
    private static final long RECALL_MS = 320;
    private static final long REVERT_WAIT_MS = 5000;
    private static final long REVERT_FADE_MS = 800;

    private static final float WILD = 450f;
    private static final float STRAIN_SECONDS = 1.5f;

    private static final float SLIME_BOUNCE = 0.8f;
    private static final float DULL_BOUNCE = 0.25f;
    private static final float BOUNCE_SPEED = 30f * STEP;

    private static final float FEATHER_DRAG = 0.85f;
    private static final float FEATHER_SWAY = 30f * STEP;
    private static final float FEATHER_TILT = 0.6f;
    private static final float FEATHER_RATE = 3f;

    private static final float GRAB = 40f;

    static final class Loose {
        Object key;
        ItemStack stack;
        float x;
        float y;
        float px;
        float py;
        float angle;
        float spin;
        boolean touching;
        boolean held;
        boolean slime;
        boolean feather;
        float phase;
    }

    private final Random random = new Random();
    final List<List<Loose>> piles = new ArrayList<>();
    private final ArrayDeque<Long> reversals = new ArrayDeque<>();
    private double extreme;
    private int direction;
    private long lastNanos;
    private float backlog;
    private float clock;
    private long recallStart;
    private long spilledAt;
    private float strain;
    private long strainNanos;
    private long brokenAt;
    private boolean snapNext;
    boolean grabbing;
    private float handX;
    private float handY;

    boolean active() {
        return !piles.isEmpty();
    }

    boolean recalling() {
        return recallStart != 0;
    }

    float revertFade() {
        if (!active() || recalling()) {
            return 0f;
        }
        long shown = System.currentTimeMillis() - spilledAt - REVERT_WAIT_MS;
        return Mth.clamp(shown / (float) REVERT_FADE_MS, 0f, 1f);
    }

    boolean broken() {
        return brokenAt != 0;
    }

    int rattle() {
        return straining() ? Math.round((float) Math.sin(System.currentTimeMillis() / 18.0) * strain * 3f) : 0;
    }

    boolean straining() {
        return strain > 0.1f && !broken() && !recalling();
    }

    boolean strainDivider(List<Pane> panes) {
        long now = System.nanoTime();
        float seconds = Math.min(0.05f, (now - strainNanos) / 1_000_000_000f);
        strainNanos = now;
        if (broken() || recalling() || piles.size() < 2 || panes.size() < 2) {
            return false;
        }
        int crowded = speed(piles.get(0)) > speed(piles.get(1)) ? 0 : 1;
        boolean wild = speed(piles.get(crowded)) > WILD;
        strain = Mth.clamp(strain + (wild ? seconds / STRAIN_SECONDS : -seconds), 0f, 1f);
        if (strain < 1f && !snapNext) {
            return false;
        }
        snapNext = false;
        brokenAt = System.currentTimeMillis();
        int toward = crowded == 0 ? 1 : -1;
        for (Loose item : piles.get(crowded)) {
            item.px = item.x - toward * (60f + random.nextFloat() * 260f) * STEP;
            item.py = item.y + random.nextFloat() * 160f * STEP;
            item.spin = random.nextFloat() * 16f - 8f;
        }
        piles.get(0).addAll(piles.remove(1));
        return true;
    }

    // Average pixels per second
    private float speed(List<Loose> pile) {
        float total = 0f;
        for (Loose item : pile) {
            total += (float) Math.hypot(item.x - item.px, item.y - item.py);
        }
        return pile.isEmpty() ? 0f : total / pile.size() / STEP;
    }

    void renderBroken(GuiGraphics g, int x, int top, int bottom, int half, int line, int color) {
        float seconds = (System.currentTimeMillis() - brokenAt) / 1000f;
        float kept = 1f;
        if (recalling()) {
            float left = 1f - Mth.clamp((System.currentTimeMillis() - recallStart) / (float) RECALL_MS, 0f, 1f);
            kept = left * left;
        }
        int pieces = 5;
        float length = (bottom - top) / (float) pieces;
        for (int i = 0; i < pieces; i++) {
            float start = top + length * (i + 0.5f);
            float fallen = Math.min(bottom - 3 - start, 0.5f * GRAVITY * seconds * seconds * (1f - i * 0.04f));
            float turn = (i % 2 == 0 ? 1.5f : -1.62f) * Math.min(1f, seconds * 2.2f);
            float drift = (i - 2) * 9f * Math.min(1f, seconds * 1.6f);
            int piece = Math.round(length / 2f) - 1;
            g.pose().pushPose();
            g.pose().translate(x + drift * kept, start + fallen * kept, 0f);
            g.pose().mulPose(Axis.ZP.rotation(turn * kept));
            g.fill(0, -piece, 1, piece, line);
            if (i == pieces / 2) {
                g.fill(-1, -Math.min(piece, half), 2, Math.min(piece, half), color);
            }
            g.pose().popPose();
        }
    }

    void press(double x) {
        extreme = x;
        direction = 0;
        reversals.clear();
    }

    boolean drag(double x, long now) {
        double moved = x - extreme;
        if (moved * direction > 0) {
            extreme = x;
        } else if (Math.abs(moved) >= SWING) {
            if (direction != 0) {
                reversals.add(now);
            }
            direction = moved > 0 ? 1 : -1;
            extreme = x;
            reversals.removeIf(time -> now - time > WINDOW_MS);
            return reversals.size() >= REVERSALS;
        }
        return false;
    }

    void start(List<Pane> panes) {
        for (Pane pane : panes) {
            List<Loose> pile = new ArrayList<>();
            for (Home home : pane.homes()) {
                if (home.stack().isEmpty()) {
                    continue;
                }
                Loose item = new Loose();
                item.key = home.key();
                item.stack = home.stack();
                item.x = item.px = home.x() + 8f;
                item.y = item.py = home.y() + 8f;
                item.slime = item.stack.is(Items.SLIME_BLOCK);
                item.feather = item.stack.is(Items.FEATHER);
                item.phase = random.nextFloat() * Mth.TWO_PI;
                pile.add(item);
            }
            piles.add(pile);
        }
        spilledAt = System.currentTimeMillis();
        lastNanos = System.nanoTime();
        kick();
    }

    void kick() {
        for (List<Loose> pile : piles) {
            for (Loose item : pile) {
                item.px = item.x - (random.nextFloat() * 240f - 120f) * STEP;
                item.py = item.y + (60f + random.nextFloat() * 180f) * STEP;
                item.spin = random.nextFloat() * 16f - 8f;
            }
        }
    }

    void snap() {
        snapNext = true;
    }

    void recall() {
        if (!active() || recalling()) {
            return;
        }
        recallStart = System.currentTimeMillis();
        for (List<Loose> pile : piles) {
            for (Loose item : pile) {
                item.angle = (float) Math.IEEEremainder(item.angle, Math.PI * 2);
            }
        }
    }

    void clear() {
        piles.clear();
        recallStart = 0;
        strain = 0f;
        brokenAt = 0;
        snapNext = false;
        grabbing = false;
    }

    void render(GuiGraphics g, List<Pane> panes, int mouseX, int mouseY) {
        handX = mouseX;
        handY = mouseY;
        float back = 0f;
        if (recalling()) {
            float t = Mth.clamp((System.currentTimeMillis() - recallStart) / (float) RECALL_MS, 0f, 1f);
            if (t >= 1f) {
                clear();
                return;
            }
            float inv = 1f - t;
            back = 1f - inv * inv * inv;
        } else {
            simulate(panes);
        }
        Map<Object, Home> homes = new HashMap<>();
        if (recalling()) {
            panes.forEach(pane -> pane.homes().forEach(home -> homes.put(home.key(), home)));
        }
        for (int i = 0; i < piles.size() && i < panes.size(); i++) {
            Pane pane = panes.get(i);
            g.enableScissor(pane.left(), pane.top(), pane.right(), pane.bottom());
            for (Loose item : piles.get(i)) {
                draw(g, item, homes.get(item.key), back);
            }
            g.disableScissor();
        }
    }

    private void draw(GuiGraphics g, Loose item, Home home, float back) {
        float x = item.x;
        float y = item.y;
        float angle = item.angle;
        float scale = 1f;
        if (recalling()) {
            if (home == null) {
                scale = 1f - back;
            } else {
                x = Mth.lerp(back, x, home.x() + 8f);
                y = Mth.lerp(back, y, home.y() + 8f);
                angle *= 1f - back;
            }
        }
        g.pose().pushPose();
        g.pose().translate(x, y, 40f);
        g.pose().mulPose(Axis.ZP.rotation(angle));
        g.pose().scale(scale, scale, 1f);
        g.pose().translate(-8f, -8f, 0f);
        if (!IconAtlas.draw(g, item.stack, 0, 0)) {
            SafeIcon.render(g, item.stack, 0, 0);
        }
        g.pose().popPose();
    }

    private void simulate(List<Pane> panes) {
        long now = System.nanoTime();
        backlog += Math.min(0.05f, (now - lastNanos) / 1_000_000_000f);
        lastNanos = now;
        while (backlog >= STEP) {
            backlog -= STEP;
            step(panes);
        }
    }

    void step(List<Pane> panes) {
        clock += STEP;
        for (int i = 0; i < piles.size() && i < panes.size(); i++) {
            step(piles.get(i), panes.get(i));
        }
    }

    private void step(List<Loose> pile, Pane pane) {
        float left = pane.left() + REACH;
        float right = Math.max(left, pane.right() - REACH);
        float top = pane.top() + REACH;
        float floor = Math.max(top, pane.bottom() - REACH);
        for (Loose item : pile) {
            item.held = grabbing && (item.held || Math.hypot(handX - item.x, handY - item.y) < GRAB);
            float drag = item.held ? 0.75f : 0.996f;
            float vx = (item.x - item.px) * drag;
            float vy = (item.y - item.py) * drag;
            boolean drifting = item.feather && !item.held && !item.touching && vy > 0f;
            if (drifting) {
                vy *= FEATHER_DRAG;
            }
            item.px = item.x;
            item.py = item.y;
            item.x += vx;
            item.y += vy + GRAVITY * STEP * STEP;
            if (item.held) {
                item.x += (handX - item.x) * 0.08f;
                item.y += (handY - item.y) * 0.08f;
            }
            if (drifting) {
                float sway = clock * FEATHER_RATE + item.phase;
                float drift = Mth.sin(sway) * FEATHER_SWAY;
                item.x += drift;
                item.px += drift;
                item.spin = 0f;
                item.angle = (float) Math.IEEEremainder(item.angle, Math.PI * 2);
                item.angle += (Mth.cos(sway) * FEATHER_TILT - item.angle) * 0.05f;
            }
            item.angle += item.spin * STEP;
            item.touching = false;
            if (item.y > floor) {
                float speed = item.y - item.py;
                item.py = floor + speed * (item.slime && speed > BOUNCE_SPEED ? SLIME_BOUNCE : DULL_BOUNCE);
                item.y = floor;
                item.touching = true;
            }
        }
        for (int pass = 0; pass < ITERATIONS; pass++) {
            pile.sort(Comparator.comparingDouble(item -> item.x));
            for (int a = 0; a < pile.size(); a++) {
                Loose first = pile.get(a);
                for (int b = a + 1; b < pile.size(); b++) {
                    Loose second = pile.get(b);
                    float dx = second.x - first.x;
                    if (dx >= RADIUS * 2) {
                        break;
                    }
                    separate(first, second, dx, second.y - first.y);
                }
            }
            for (Loose item : pile) {
                item.x = Mth.clamp(item.x, left, right);
                item.y = Mth.clamp(item.y, top, floor);
            }
        }
        for (Loose item : pile) {
            if (!item.touching) {
                continue;
            }
            item.spin *= 0.9f;
            item.px = item.x - (item.x - item.px) * 0.85f;
            if (Math.abs(item.x - item.px) < 0.03f && Math.abs(item.y - item.py) < 0.03f) {
                item.px = item.x;
                item.py = item.y;
                item.spin = 0f;
            }
        }
    }

    private void separate(Loose first, Loose second, float dx, float dy) {
        float squared = dx * dx + dy * dy;
        if (squared >= RADIUS * RADIUS * 4) {
            return;
        }
        float distance = Mth.sqrt(squared);
        float nx = distance > 0.001f ? dx / distance : random.nextFloat() - 0.5f;
        float ny = distance > 0.001f ? dy / distance : -0.5f;
        float push = (RADIUS * 2 - distance) / 2f;
        float closing = first.slime || second.slime ? approach(first, second, nx, ny) : 0f;
        first.x -= nx * push;
        first.y -= ny * push;
        second.x += nx * push;
        second.y += ny * push;
        first.touching = true;
        second.touching = true;
        if (closing > BOUNCE_SPEED) {
            float missing = Math.max(0f, closing * SLIME_BOUNCE + approach(first, second, nx, ny)) / 2f;
            first.px += nx * missing;
            first.py += ny * missing;
            second.px -= nx * missing;
            second.py -= ny * missing;
        }
    }

    private static float approach(Loose first, Loose second, float nx, float ny) {
        return ((first.x - first.px) - (second.x - second.px)) * nx
                + ((first.y - first.py) - (second.y - second.py)) * ny;
    }
}
