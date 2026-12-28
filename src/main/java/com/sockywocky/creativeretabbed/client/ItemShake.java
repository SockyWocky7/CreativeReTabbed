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
    private static final float SLIME_SNAP_SPEED = 300f * STEP;

    private static final float SLIME_BOUNCE = 1.6f;
    private static final float SLIME_HOP = 320f * STEP;
    private static final float SLIME_TOP_SPEED = 1100f * STEP;
    private static final float SLIME_DRAG = 0.9995f;
    private static final float SLIME_SHARE = 0.85f;
    private static final float LIVELY_SECONDS = 7f;
    private static final float CALMING_SECONDS = 7f;

    private static final float STRETCH = 0.25f;
    private static final float SQUASH = 0.45f;
    private static final float MAX_DEFORM = 0.4f;
    private static final float JELLY_STIFFNESS = 900f;
    private static final float JELLY_DAMPING = 20f;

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
        float calm;
        float stretchX;
        float stretchY;
        float stretchSpeedX;
        float stretchSpeedY;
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
        int slimy = slimePile();
        int crowded = slimy >= 0 ? slimy : speed(piles.get(0)) > speed(piles.get(1)) ? 0 : 1;
        boolean wild = speed(piles.get(crowded)) > WILD;
        strain = Mth.clamp(strain + (wild ? seconds / STRAIN_SECONDS : -seconds), 0f, 1f);
        if (strain < 1f && !snapNext && slimy < 0) {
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

    private int slimePile() {
        for (int i = 0; i < piles.size(); i++) {
            for (Loose item : piles.get(i)) {
                if (item.slime && Math.hypot(item.x - item.px, item.y - item.py) > SLIME_SNAP_SPEED) {
                    return i;
                }
            }
        }
        return -1;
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
                item.slime = item.stack.is(Items.SLIME_BLOCK) || item.stack.is(Items.SLIME_BALL);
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
                item.calm = 0f;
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
        float stretch = (float) Math.hypot(item.stretchX, item.stretchY) * (1f - back);
        if (stretch > 0.01f) {
            float axis = (float) Math.atan2(item.stretchY, item.stretchX) / 2f;
            float along = (float) Math.exp(stretch);
            g.pose().mulPose(Axis.ZP.rotation(axis));
            g.pose().scale(along, 1f / along, 1f);
            g.pose().mulPose(Axis.ZP.rotation(-axis));
        }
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
            float drag = item.held ? 0.75f : item.slime ? SLIME_DRAG : 0.996f;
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
                item.calm = 0f;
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
                item.py = floor + (bouncy(item) ? spring(item, speed, 0f, 1f) : speed * DULL_BOUNCE);
                item.y = floor;
                item.touching = true;
            }
            if (item.slime) {
                item.calm += STEP;
                if (bouncy(item)) {
                    bounceOffSides(item, left, right, top);
                }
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
            if (item.slime) {
                wobble(item);
            }
            if (!item.touching || bouncy(item)) {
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

    private static float liveliness(Loose item) {
        return Mth.clamp((LIVELY_SECONDS - item.calm) / CALMING_SECONDS, 0f, 1f);
    }

    private static boolean bouncy(Loose item) {
        return item.slime && !item.held && item.calm < LIVELY_SECONDS;
    }

    private static float spring(Loose item, float speed, float nx, float ny) {
        squash(item, speed, nx, ny);
        float lively = liveliness(item);
        float leaving = Math.max(speed * Mth.lerp(lively, DULL_BOUNCE, SLIME_BOUNCE), SLIME_HOP * lively);
        return Math.min(leaving, SLIME_TOP_SPEED);
    }

    private static void squash(Loose item, float speed, float nx, float ny) {
        if (speed <= BOUNCE_SPEED) {
            return;
        }
        float force = Mth.sqrt(Math.min(1f, speed / SLIME_TOP_SPEED));
        item.stretchX = Mth.lerp(force, item.stretchX, -SQUASH * (nx * nx - ny * ny));
        item.stretchY = Mth.lerp(force, item.stretchY, -SQUASH * 2f * nx * ny);
        item.stretchSpeedX *= 1f - force;
        item.stretchSpeedY *= 1f - force;
        limitStretch(item);
    }

    private static void wobble(Loose item) {
        float vx = item.x - item.px;
        float vy = item.y - item.py;
        float speed = (float) Math.hypot(vx, vy);
        float wantedX = 0f;
        float wantedY = 0f;
        if (speed > BOUNCE_SPEED) {
            float amount = STRETCH * Math.min(1f, speed / SLIME_TOP_SPEED) / (speed * speed);
            wantedX = amount * (vx * vx - vy * vy);
            wantedY = amount * 2f * vx * vy;
        }
        item.stretchSpeedX += ((wantedX - item.stretchX) * JELLY_STIFFNESS - item.stretchSpeedX * JELLY_DAMPING) * STEP;
        item.stretchSpeedY += ((wantedY - item.stretchY) * JELLY_STIFFNESS - item.stretchSpeedY * JELLY_DAMPING) * STEP;
        item.stretchX += item.stretchSpeedX * STEP;
        item.stretchY += item.stretchSpeedY * STEP;
        limitStretch(item);
    }

    private static void limitStretch(Loose item) {
        float stretch = (float) Math.hypot(item.stretchX, item.stretchY);
        if (stretch > MAX_DEFORM) {
            item.stretchX *= MAX_DEFORM / stretch;
            item.stretchY *= MAX_DEFORM / stretch;
        }
    }

    private static void bounceOffSides(Loose item, float left, float right, float top) {
        if (item.x < left) {
            item.px = left - spring(item, Math.max(0f, item.px - item.x), 1f, 0f);
            item.x = left;
        } else if (item.x > right) {
            item.px = right + spring(item, Math.max(0f, item.x - item.px), 1f, 0f);
            item.x = right;
        }
        if (item.y < top) {
            item.py = top - spring(item, Math.max(0f, item.py - item.y), 0f, 1f);
            item.y = top;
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
        boolean firstBouncy = bouncy(first);
        boolean secondBouncy = bouncy(second);
        if (closing > 0f && (firstBouncy || secondBouncy)) {
            float leaving = Math.max(firstBouncy ? spring(first, closing, nx, ny) : 0f,
                    secondBouncy ? spring(second, closing, nx, ny) : 0f);
            float missing = Math.max(0f, leaving + approach(first, second, nx, ny));
            float share = firstBouncy == secondBouncy ? 0.5f : firstBouncy ? SLIME_SHARE : 1f - SLIME_SHARE;
            first.px += nx * missing * share;
            first.py += ny * missing * share;
            second.px -= nx * missing * (1f - share);
            second.py -= ny * missing * (1f - share);
        }
    }

    private static float approach(Loose first, Loose second, float nx, float ny) {
        return ((first.x - first.px) - (second.x - second.px)) * nx
                + ((first.y - first.py) - (second.y - second.py)) * ny;
    }
}
