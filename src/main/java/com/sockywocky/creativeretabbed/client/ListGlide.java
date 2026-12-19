package com.sockywocky.creativeretabbed.client;

import net.minecraft.client.gui.components.AbstractSelectionList;

public final class ListGlide {

    // State
    private final SmoothScroll scroll = new SmoothScroll();
    private boolean init;
    private double displayed;

    // Rendering
    public void beforeRender(AbstractSelectionList<?> list) {
        double current = list.getScrollAmount();
        if (!init || Math.abs(current - displayed) > 0.01d) {
            init = true;
            scroll.jumpTo(current);
        }
        displayed = scroll.advance();
        list.setScrollAmount(displayed);
    }

    // Mouse wheel
    public boolean wheel(AbstractSelectionList<?> list, double amount) {
        beginScroll(list);
        list.setScrollAmount(list.getScrollAmount() - amount * SmoothScroll.WHEEL_STEP);
        endScroll(list);
        return true;
    }

    // Scroll target
    public double target() {
        return scroll.target();
    }

    public void beginScroll(AbstractSelectionList<?> list) {
        list.setScrollAmount(scroll.target());
    }

    public void endScroll(AbstractSelectionList<?> list) {
        scroll.setTarget(list.getScrollAmount());
        list.setScrollAmount(displayed);
    }
}
