package com.sockywocky.creativeretabbed.compat.emi;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.mojang.blaze3d.systems.RenderSystem;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.client.HoverFade;
import com.sockywocky.creativeretabbed.client.SmoothGrid;
import com.sockywocky.creativeretabbed.client.SmoothScroll;

import dev.emi.emi.EmiPort;
import dev.emi.emi.EmiRenderHelper;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.bom.BoM;
import dev.emi.emi.config.EmiConfig;
import dev.emi.emi.config.SidebarType;
import dev.emi.emi.runtime.EmiDrawContext;
import dev.emi.emi.runtime.EmiHidden;
import dev.emi.emi.screen.EmiScreenManager;
import dev.emi.emi.screen.EmiScreenManager.ScreenSpace;
import dev.emi.emi.screen.EmiScreenManager.SidebarPanel;
import dev.emi.emi.screen.StackBatcher;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.fml.ModList;

public final class EmiSidebarScroll {
    // Construction
    private EmiSidebarScroll() {}

    // Constants
    private static final int CELL = 18;
    private static final int WHEEL_ROWS = 2;
    private static final int HIDDEN_TINT = 0x33FF0000;
    private static final int DEFAULTED_TINT = 0x3300FF00;
    private static final int BAR_TRACK = 0x55555555;
    private static final int BAR_HIT = 4;
    private static final boolean EMI_PLUS_PLUS = ModList.get().isLoaded("emixx");
    private static final Set<SidebarType> SCROLLING = EnumSet.of(SidebarType.INDEX, SidebarType.CRAFTABLES,
            SidebarType.LOOKUP_HISTORY, SidebarType.CRAFT_HISTORY);

    // Types
    private record Row(int start, int count) {}

    private record Bar(int left, int y, int width, int thumbX, int thumb, int max) {}

    private static final class State {
        SidebarType type;
        List<Row> rows = List.of();
        int[] rowOfIndex = new int[0];
        List<?> builtFrom;
        int builtSize = -1;
        int builtColumns = -1;
        CreativeModeTab builtTab;
        final SmoothScroll scroll = new SmoothScroll();
        final HoverFade fade = new HoverFade();
        int shown;
        ScreenSpace batchedSpace;
        int batchedFirst = -1;
        int batchedLast = -1;
        int batchedScroll;
    }

    // State
    private static final Map<SidebarPanel, State> STATES = new IdentityHashMap<>();
    private static SidebarPanel dragging;
    private static int dragGrab;

    // Panel checks
    public static boolean active(ScreenSpace space) {
        return panelOf(space) != null;
    }

    public static boolean active(SidebarPanel panel) {
        return panel != null && panel.space != null && panelOf(panel.space) == panel;
    }

    private static SidebarPanel panelOf(ScreenSpace space) {
        if (space == null || space.pageSize <= 0 || !Config.recipeViewerSmoothScroll()) {
            return null;
        }
        SidebarType type = space.getType();
        if (!SCROLLING.contains(type)) {
            return null;
        }
        SidebarPanel panel = EmiScreenManager.getPanelFor(type);
        return panel != null && panel.space == space ? panel : null;
    }

    // Panel state
    private static State stateOf(ScreenSpace space) {
        SidebarPanel panel = panelOf(space);
        State state = STATES.computeIfAbsent(panel, p -> new State());
        ensure(state, space);
        return state;
    }

    // Rendering
    public static void render(ScreenSpace space, EmiDrawContext context, int mouseX, int mouseY, float delta) {
        State state = stateOf(space);
        int max = maxScroll(state, space);
        clampTarget(state, max);
        state.shown = (int) Math.round(Mth.clamp(state.scroll.advance(), 0d, max));
        if (state.rows.isEmpty()) {
            return;
        }
        int width = space.tw * CELL;
        int height = space.th * CELL;
        int firstRow = Math.min(state.rows.size() - 1, state.shown / CELL);
        int lastRow = Math.min(state.rows.size() - 1, (state.shown + height - 1) / CELL);
        List<? extends EmiIngredient> stacks = space.getStacks();
        GuiGraphics g = context.raw();
        SmoothGrid.beginClip(g, space.tx, space.ty, width, height);
        try {
            RenderSystem.enableDepthTest();
            EmiPort.setPositionTexShader();
            context.setColor(1f, 1f, 1f, 1f);
            drawHighlights(state, space, context, stacks.size(), mouseX, mouseY);
            drawItems(state, space, context, stacks, firstRow, lastRow, delta);
            if (EMI_PLUS_PLUS) {
                drawGroupBorders(state, space, context, stacks, firstRow, lastRow);
            }
        } finally {
            SmoothGrid.endClip(g);
        }
    }

    // Mouse lookup
    public static int indexAt(ScreenSpace space, int mouseX, int mouseY) {
        State state = stateOf(space);
        int left = space.tx;
        int top = space.ty;
        if (mouseX < left || mouseY < top || mouseX >= left + space.tw * CELL || mouseY >= top + space.th * CELL) {
            return -1;
        }
        int r = (mouseY - top + state.shown) / CELL;
        if (r < 0 || r >= state.rows.size()) {
            return -1;
        }
        Row row = state.rows.get(r);
        int k = (mouseX - left) / CELL;
        if (k >= row.count() || excluded(space, left + k * CELL, rowY(state, space, r))) {
            return -1;
        }
        int index = row.start() + k;
        return index < space.getStacks().size() ? index : -1;
    }

    // Scroll input
    public static void wheel(SidebarPanel panel, int delta) {
        scrollBy(panel, delta * WHEEL_ROWS * CELL);
    }

    public static void page(SidebarPanel panel, int delta) {
        scrollBy(panel, delta * Math.max(CELL, panel.space.th * CELL - CELL));
    }

    // Header and scroll bar
    public static void drawHeader(SidebarPanel panel, EmiDrawContext context, int mouseX, int mouseY) {
        ScreenSpace space = panel.space;
        if (!panel.header) {
            return;
        }
        State state = stateOf(space);
        int viewport = space.th * CELL;
        int content = state.rows.size() * CELL;
        int max = Math.max(0, content - viewport);
        int pages = Math.max(1, (content + viewport - 1) / viewport);
        int page = max == 0 ? 0 : Math.round(state.shown / (float) max * (pages - 1));
        Component text = EmiRenderHelper.getPageText(page + 1, pages, (space.tw - 3) * CELL);
        Font font = Minecraft.getInstance().font;
        int x = space.tx + space.tw * CELL / 2;
        int maxLeft = (space.tw - 2) * CELL / 2 - CELL;
        int w = font.width(text) / 2;
        if (w > maxLeft) {
            x += w - maxLeft;
        }
        context.drawCenteredText(text, x, space.ty - 15);
        Bar bar = bar(state, space);
        if (bar != null) {
            boolean lit = dragging == panel || overBar(bar, mouseX, mouseY);
            context.fill(bar.left(), bar.y(), bar.width(), 2, BAR_TRACK);
            context.fill(bar.thumbX(), lit ? bar.y() - 1 : bar.y(), bar.thumb(), lit ? 4 : 2, -1);
        }
    }

    // Scroll bar dragging
    public static boolean pressBar(double mouseX, double mouseY, int button) {
        if (button != 0) {
            return false;
        }
        for (SidebarType type : SCROLLING) {
            SidebarPanel panel = EmiScreenManager.getPanelFor(type);
            if (!active(panel) || !panel.header || !panel.isVisible()) {
                continue;
            }
            State state = stateOf(panel.space);
            Bar bar = bar(state, panel.space);
            if (bar == null || !overBar(bar, (int) mouseX, (int) mouseY)) {
                continue;
            }
            dragging = panel;
            int mx = (int) mouseX;
            dragGrab = mx >= bar.thumbX() && mx < bar.thumbX() + bar.thumb() ? mx - bar.thumbX() : bar.thumb() / 2;
            dragBar(mouseX);
            return true;
        }
        return false;
    }

    public static boolean dragBar(double mouseX) {
        SidebarPanel panel = dragging;
        if (panel == null) {
            return false;
        }
        if (!active(panel)) {
            dragging = null;
            return false;
        }
        State state = stateOf(panel.space);
        Bar bar = bar(state, panel.space);
        if (bar == null) {
            return true;
        }
        int travel = Math.max(1, bar.width() - bar.thumb());
        double fraction = Mth.clamp((mouseX - dragGrab - bar.left()) / travel, 0d, 1d);
        state.scroll.setTarget(Math.round(fraction * bar.max()));
        return true;
    }

    public static boolean releaseBar() {
        boolean was = dragging != null;
        dragging = null;
        return was;
    }

    // Highlight drawing
    public static void fillHighlight(EmiDrawContext context, int x, int y, int w, int h, int color) {
        context.push();
        RenderSystem.colorMask(true, true, true, false);
        context.fill(x, y, w, h, color);
        RenderSystem.colorMask(true, true, true, true);
        context.pop();
    }

    // Scroll bar geometry
    private static Bar bar(State state, ScreenSpace space) {
        int viewport = space.th * CELL;
        int content = state.rows.size() * CELL;
        int max = Math.max(0, content - viewport);
        if (max <= 0 || space.tw <= 2) {
            return null;
        }
        int left = space.tx + CELL;
        int width = space.tw * CELL - 2 * CELL;
        int thumb = Math.max(4, width * viewport / content);
        int thumbX = left + Math.round((width - thumb) * (state.shown / (float) max));
        return new Bar(left, space.ty - 4, width, thumbX, thumb, max);
    }

    private static boolean overBar(Bar bar, int mouseX, int mouseY) {
        return mouseX >= bar.left() && mouseX < bar.left() + bar.width() && mouseY >= bar.y() - BAR_HIT
                && mouseY < bar.y() + 2 + BAR_HIT;
    }

    // Scroll math
    private static void scrollBy(SidebarPanel panel, int pixels) {
        if (panel.space == null) {
            return;
        }
        State state = stateOf(panel.space);
        int max = maxScroll(state, panel.space);
        state.scroll.setTarget(Mth.clamp(state.scroll.target() + pixels, 0d, max));
    }

    private static void clampTarget(State state, int max) {
        double target = state.scroll.target();
        if (target > max || target < 0d) {
            state.scroll.setTarget(Mth.clamp(target, 0d, max));
        }
    }

    private static int maxScroll(State state, ScreenSpace space) {
        return Math.max(0, state.rows.size() * CELL - space.th * CELL);
    }

    private static int rowY(State state, ScreenSpace space, int row) {
        return space.ty + row * CELL - state.shown;
    }

    // Row layout
    private static void ensure(State state, ScreenSpace space) {
        SidebarType type = space.getType();
        List<? extends EmiIngredient> stacks = space.getStacks();
        int columns = Math.max(1, space.tw);
        boolean index = type == SidebarType.INDEX;
        CreativeModeTab tab = index && EMI_PLUS_PLUS ? EmiPlusPlusTabs.selected() : null;
        if (type == state.type && stacks == state.builtFrom && stacks.size() == state.builtSize
                && columns == state.builtColumns && tab == state.builtTab) {
            return;
        }
        boolean reset = type != state.type || tab != state.builtTab || (index && stacks.size() != state.builtSize);
        build(state, stacks.size(), columns);
        state.type = type;
        state.builtFrom = stacks;
        state.builtSize = stacks.size();
        state.builtColumns = columns;
        state.builtTab = tab;
        state.batchedFirst = -1;
        state.fade.reset();
        if (reset) {
            state.scroll.jumpTo(0d);
            state.shown = 0;
        }
    }

    private static void build(State state, int n, int columns) {
        List<Row> out = new ArrayList<>(n / columns + 1);
        int[] rowOf = new int[n];
        for (int start = 0; start < n; start += columns) {
            int count = Math.min(columns, n - start);
            for (int i = start; i < start + count; i++) {
                rowOf[i] = out.size();
            }
            out.add(new Row(start, count));
        }
        state.rows = out;
        state.rowOfIndex = rowOf;
    }

    // Exclusion zones
    private static boolean excluded(ScreenSpace space, int x, int y) {
        if (!(space instanceof EmiSpaceExtras extras)) {
            return false;
        }
        int rx = x + CELL - 1;
        int ry = y + CELL - 1;
        for (Bounds rect : extras.creativeretabbed$exclusion()) {
            if (rect.contains(x, y) || rect.contains(rx, y) || rect.contains(x, ry) || rect.contains(rx, ry)) {
                return true;
            }
        }
        return false;
    }

    // Drawing highlights and items
    private static void drawHighlights(State state, ScreenSpace space, EmiDrawContext context, int count,
            int mouseX, int mouseY) {
        int hovered = EmiConfig.showHoverOverlay ? indexAt(space, mouseX, mouseY) : -1;
        state.fade.frame(hovered >= 0 ? Integer.valueOf(hovered) : null);
        int base = Config.itemHighlightColor();
        state.fade.forEachActive((key, strength) -> {
            int index = (Integer) key;
            if (index >= count || index >= state.rowOfIndex.length) {
                return;
            }
            int r = state.rowOfIndex[index];
            Row row = state.rows.get(r);
            int color = HoverFade.scale(base, strength);
            if (color != 0) {
                fillHighlight(context, space.tx + (index - row.start()) * CELL, rowY(state, space, r), CELL, CELL,
                        color);
            }
        });
    }

    private static void drawItems(State state, ScreenSpace space, EmiDrawContext context,
            List<? extends EmiIngredient> stacks, int firstRow, int lastRow, float delta) {
        StackBatcher batcher = space.batcher;
        if (space != state.batchedSpace || firstRow != state.batchedFirst || lastRow != state.batchedLast) {
            batcher.repopulate();
        }
        batcher.begin(0, 0, 0);
        if (!batcher.isPopulated()) {
            state.batchedSpace = space;
            state.batchedFirst = firstRow;
            state.batchedLast = lastRow;
            state.batchedScroll = state.shown;
        } else {
            batcher.begin(0, state.batchedScroll - state.shown, 0);
        }
        boolean index = state.type == SidebarType.INDEX;
        GuiGraphics g = context.raw();
        context.push();
        for (int r = firstRow; r <= lastRow; r++) {
            Row row = state.rows.get(r);
            int y = rowY(state, space, r);
            for (int k = 0; k < row.count(); k++) {
                int i = row.start() + k;
                if (i >= stacks.size()) {
                    break;
                }
                int x = space.tx + k * CELL;
                if (excluded(space, x, y)) {
                    continue;
                }
                EmiIngredient stack = stacks.get(i);
                batcher.render(stack, g, x + 1, y + 1, delta);
                if (!index) {
                    continue;
                }
                if (EmiConfig.editMode && EmiHidden.isHidden(stack)) {
                    RenderSystem.enableDepthTest();
                    context.fill(x, y, CELL, CELL, HIDDEN_TINT);
                } else if (EmiConfig.highlightDefaulted && BoM.getRecipe(stack) != null) {
                    RenderSystem.enableDepthTest();
                    context.fill(x, y, CELL, CELL, DEFAULTED_TINT);
                }
            }
        }
        batcher.draw();
        context.pop();
    }

    // EMI++ group borders
    private static void drawGroupBorders(State state, ScreenSpace space, EmiDrawContext context,
            List<? extends EmiIngredient> stacks, int firstRow, int lastRow) {
        int tw = space.tw;
        int visible = lastRow - firstRow + 1;
        Object[][] groups = new Object[visible][tw];
        int[][] colors = new int[visible][tw];
        boolean any = false;
        for (int r = firstRow; r <= lastRow; r++) {
            Row row = state.rows.get(r);
            for (int k = 0; k < row.count() && k < tw; k++) {
                int i = row.start() + k;
                if (i >= stacks.size()) {
                    break;
                }
                Object group = EmiPlusPlusTabs.groupOf(stacks.get(i));
                if (group != null) {
                    groups[r - firstRow][k] = group;
                    colors[r - firstRow][k] = EmiPlusPlusTabs.borderColor(stacks.get(i));
                    any = true;
                }
            }
        }
        if (!any) {
            return;
        }
        for (int yo = 0; yo < visible; yo++) {
            for (int xo = 0; xo < tw; xo++) {
                Object group = groups[yo][xo];
                if (group == null) {
                    continue;
                }
                int px = space.tx + xo * CELL;
                int py = rowY(state, space, firstRow + yo);
                int c = colors[yo][xo];
                boolean up = same(groups, yo - 1, xo, group);
                boolean down = same(groups, yo + 1, xo, group);
                boolean leftSame = same(groups, yo, xo - 1, group);
                boolean rightSame = same(groups, yo, xo + 1, group);
                if (!up) {
                    context.fill(px, py, CELL, 1, c);
                }
                if (!down) {
                    context.fill(px, py + CELL - 1, CELL, 1, c);
                }
                if (!leftSame) {
                    context.fill(px, py, 1, CELL, c);
                }
                if (!rightSame) {
                    context.fill(px + CELL - 1, py, 1, CELL, c);
                }
                if (up && leftSame && !same(groups, yo - 1, xo - 1, group)) {
                    context.fill(px, py, 1, 1, c);
                }
                if (up && rightSame && !same(groups, yo - 1, xo + 1, group)) {
                    context.fill(px + CELL - 1, py, 1, 1, c);
                }
                if (down && leftSame && !same(groups, yo + 1, xo - 1, group)) {
                    context.fill(px, py + CELL - 1, 1, 1, c);
                }
                if (down && rightSame && !same(groups, yo + 1, xo + 1, group)) {
                    context.fill(px + CELL - 1, py + CELL - 1, 1, 1, c);
                }
            }
        }
    }

    // Helpers
    private static boolean same(Object[][] groups, int y, int x, Object group) {
        return y >= 0 && y < groups.length && x >= 0 && x < groups[y].length && groups[y][x] == group;
    }
}
