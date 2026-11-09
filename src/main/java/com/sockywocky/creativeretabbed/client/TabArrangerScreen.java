package com.sockywocky.creativeretabbed.client;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.mcexpanded.fancytabsections.FancyTabSections;
import net.mcexpanded.fancytabsections.Section.Section;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTab;
import net.neoforged.neoforge.common.CreativeModeTabRegistry;

import com.sockywocky.creativeretabbed.AbsorbedTabs;
import com.sockywocky.creativeretabbed.Config;
import com.sockywocky.creativeretabbed.TabOrder;
import com.sockywocky.creativeretabbed.ReTabbed;

public class TabArrangerScreen extends Screen {

    // Constants
    private static final int TOOL = 20;
    private static final int STRIP_TOP = 4;
    private static final int STRIP_H = 26;

    // State
    private final List<CreativeModeTab> order = new ArrayList<>();

    private ArrangerBoard board;
    private final UndoStack<List<CreativeModeTab>> history = new UndoStack<>();
    private Button undoButton;
    private Button redoButton;
    private ToolIconButton addPageButton;
    private ToolIconButton moreButton;
    private EditorMenu menu;
    private int stripDivider;
    // Guided tour
    private final MenuTour tour = new MenuTour(Config.Tour.ARRANGER, this::tourReady)
            .add(MenuTour.page("arranger.move", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.BOARD_MOVE, this::tourTabs)
                    .target(() -> board.pageRect(0)))
            .add(MenuTour.page("arranger.pages", MenuTour.Kind.PLAIN)
                    .pic(MenuTour.Pic.BOARD_PAGE, this::tourTabs)
                    .target(this::pagesRect))
            .add(MenuTour.page("arranger.undo", MenuTour.Kind.LAST)
                    .target(this::toolsRect));

    // Construction
    public TabArrangerScreen() {
        super(Component.translatable("creativeretabbed.arranger.title"));
    }

    // Tour targets
    private boolean tourReady() {
        return board != null && menu == null && !board.busy();
    }

    private Object tourTabs() {
        return new ArrayList<>(order);
    }

    private MenuTour.Rect pagesRect() {
        return board.canAdd() ? MenuTour.Rect.of(addPageButton) : board.headerRect(0);
    }

    private MenuTour.Rect toolsRect() {
        MenuTour.Rect undo = MenuTour.Rect.of(undoButton);
        return undo == null ? MenuTour.Rect.of(moreButton) : undo.union(MenuTour.Rect.of(moreButton));
    }

    // Setup
    @Override
    protected void init() {
        if (order.isEmpty()) {
            order.addAll(arrangeableSlots());
        }
        menu = null;
        if (board == null) {
            board = new ArrangerBoard(order, this::commitBoard, this.font);
        }
        board.resize(this.width, STRIP_TOP, STRIP_H, STRIP_TOP + STRIP_H + 4, this.height - 6);
        initStrip();
    }

    // Toolbar
    private int stripToolY() {
        return STRIP_TOP + (STRIP_H - TOOL) / 2;
    }

    private ToolIconButton tool(int x, ToolGlyph glyph, Component label, Button.OnPress press) {
        return addRenderableWidget(new ToolIconButton(x, stripToolY(), TOOL, glyph, label, press)
                .look(ToolIconButton.Look.GHOST)
                .tooltip(label));
    }

    private void initStrip() {
        tool(12, ToolGlyph.BACK, Component.translatable("gui.back"), b -> onClose());
        int x = this.width - 12 - TOOL;
        moreButton = tool(x, ToolGlyph.MORE, Component.translatable("creativeretabbed.tabs.more"),
                b -> toggleMenu());
        moreButton.lit(() -> menu != null);
        x -= 5;
        stripDivider = x;
        x -= 4 + TOOL;
        redoButton = tool(x, ToolGlyph.REDO, Component.translatable("creativeretabbed.redo.tooltip"),
                b -> redo());
        x -= 2 + TOOL;
        undoButton = tool(x, ToolGlyph.UNDO, Component.translatable("creativeretabbed.undo.tooltip"),
                b -> undo());
        x -= 2 + TOOL;
        addPageButton = tool(x, ToolGlyph.PLUS, Component.translatable("creativeretabbed.board.newPage"),
                b -> board.addPage());
        addPageButton.lit(board::newPageLit);
        board.newPageTarget(x, stripToolY(), TOOL, TOOL);
        refreshHistoryButtons();
    }

    // Overflow menu
    private void toggleMenu() {
        if (menu != null) {
            menu = null;
            return;
        }
        menu = new EditorMenu(this.font, moreButton.getX() + TOOL, moreButton.getY() + TOOL + 2, true, false,
                List.of(EditorMenu.Item.of(Component.translatable("creativeretabbed.arranger.reset"),
                        this::resetOrder),
                        EditorMenu.Item.of(Component.translatable("creativeretabbed.tour.replayHere"),
                                tour::replay)),
                this.width, this.height);
    }

    // Tab lists
    static Set<ResourceLocation> foldedAway() {
        Set<ResourceLocation> folded = new HashSet<>(AbsorbedTabs.IDS);
        folded.addAll(foldedParents().keySet());
        return folded;
    }

    static Map<ResourceLocation, ResourceLocation> foldedParents() {
        Map<ResourceLocation, ResourceLocation> parents = new HashMap<>();
        for (Map.Entry<ResourceLocation, List<Section<?>>> entry : FancyTabSections.REGISTERED_TABS.entrySet()) {
            List<Section<?>> sections = entry.getValue();
            if (sections == null) {
                continue;
            }
            for (Section<?> section : sections) {
                ResourceLocation id = section.id();
                if (id != null && !id.equals(entry.getKey())) {
                    parents.put(id, entry.getKey());
                }
            }
        }
        return parents;
    }

    static List<CreativeModeTab> editableTabs() {
        List<CreativeModeTab> out = new ArrayList<>();
        for (CreativeModeTab tab : CreativeModeTabRegistry.getSortedCreativeModeTabs()) {
            if (CreativeModeTabRegistry.getDefaultTabs().contains(tab)) {
                continue;
            }
            if (BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab) != null) {
                out.add(tab);
            }
        }
        return out;
    }

    static List<CreativeModeTab> arrangeableSlots() {
        return TabOrder.slots(registryTabs());
    }

    private static List<CreativeModeTab> registryTabs() {
        Set<ResourceLocation> folded = foldedAway();
        List<CreativeModeTab> all = new ArrayList<>();
        List<CreativeModeTab> withItems = new ArrayList<>();
        for (CreativeModeTab tab : CreativeModeTabRegistry.getSortedCreativeModeTabs()) {
            if (CreativeModeTabRegistry.getDefaultTabs().contains(tab)) {
                continue;
            }
            ResourceLocation id = BuiltInRegistries.CREATIVE_MODE_TAB.getKey(tab);
            if (id != null && folded.contains(id)) {
                continue;
            }
            all.add(tab);
            if (tab.hasAnyItems()) {
                withItems.add(tab);
            }
        }
        return withItems.isEmpty() ? all : withItems;
    }

    // Board commits
    private void commitBoard(List<CreativeModeTab> next) {
        history.push(new ArrayList<>(order));
        applyOrder(next);
    }

    // Mouse input
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (tour.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        if (menu != null) {
            if (button == 0 && menu.click(mouseX, mouseY)) {
                menu = null;
            } else if (!menu.contains(mouseX, mouseY)) {
                menu = null;
            }
            return true;
        }
        if (board.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (board.mouseDragged(mouseX, mouseY)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (button == 0 && board.mouseReleased()) {
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (tour.covers(mouseX, mouseY)) {
            return true;
        }
        return board.mouseScrolled(scrollY) || super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    // Order changes
    private void applyOrder(List<CreativeModeTab> next) {
        order.clear();
        order.addAll(next);
        save();
        refreshHistoryButtons();
    }

    private boolean midDrag() {
        return board != null && board.busy();
    }

    private void undo() {
        if (!history.canUndo() || midDrag()) {
            return;
        }
        applyOrder(history.undo(new ArrayList<>(order)));
    }

    private void redo() {
        if (!history.canRedo() || midDrag()) {
            return;
        }
        applyOrder(history.redo(new ArrayList<>(order)));
    }

    private void refreshHistoryButtons() {
        if (undoButton != null) {
            undoButton.active = history.canUndo();
        }
        if (redoButton != null) {
            redoButton.active = history.canRedo();
        }
    }

    // Keyboard input
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (tour.keyPressed(keyCode)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE && menu != null) {
            menu = null;
            return true;
        }
        if (Screen.hasControlDown()) {
            if (keyCode == GLFW.GLFW_KEY_Z && Screen.hasShiftDown()) {
                redo();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_Z) {
                undo();
                return true;
            }
            if (keyCode == GLFW.GLFW_KEY_Y) {
                redo();
                return true;
            }
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    // Saving
    private void resetOrder() {
        history.push(new ArrayList<>(order));
        Config.setTabOrder(List.of());
        order.clear();
        order.addAll(arrangeableSlots());
        applyLive();
        refreshHistoryButtons();
    }

    private void save() {
        Config.setTabOrder(TabOrder.toIds(order));
        applyLive();
        Feedback.applied(Component.translatable("creativeretabbed.arranger.saved"));
    }

    private void applyLive() {
        ReTabbed.refreshTabLayout(ClientRegistries.displayParams());
    }

    // Closing
    @Override
    public void onClose() {
        ScreenNav.back();
    }

    @Override
    public void removed() {
        tour.close();
        super.removed();
    }

    // Rendering
    static void box(GuiGraphics g, int x, int y, int w, int h, int fill, int light, int dark) {
        g.fill(x, y, x + w, y + h, fill);
        g.fill(x, y, x + w - 1, y + 1, light);
        g.fill(x, y + 1, x + 1, y + h - 1, light);
        g.fill(x, y + h - 1, x + w - 1, y + h, dark);
        g.fill(x + w - 1, y, x + w, y + h, dark);
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(g, mouseX, mouseY, partialTick);
        GlassSkin.panel(g, 8, STRIP_TOP, this.width - 16, STRIP_H);
        int y = stripToolY();
        g.fill(stripDivider, y + 3, stripDivider + 1, y + TOOL - 3, 0x60FFFFFF);
        g.drawString(this.font, this.title, 12 + TOOL + 6, STRIP_TOP + (STRIP_H - 8) / 2,
                GlassSkin.titleTextColor(), GlassSkin.shadow());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        boolean masked = (menu != null && menu.contains(mouseX, mouseY)) || tour.covers(mouseX, mouseY);
        int mx = masked ? -1000 : mouseX;
        int my = masked ? -1000 : mouseY;
        addPageButton.active = board.canAdd();
        super.render(g, mx, my, partialTick);
        board.render(g, mx, my);
        if (menu != null) {
            GlassDropdown.begin(g);
            menu.render(g, this.font, mouseX, mouseY);
            GlassDropdown.end(g);
        }
        tour.render(g, this.font, this.width, this.height, mouseX, mouseY);
    }
}
