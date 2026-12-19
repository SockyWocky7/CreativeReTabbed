package com.sockywocky.creativeretabbed.client;

import java.util.List;

public interface SwooshPanels {

    // Panel bounds
    record Panel(int x, int y, int width, int height) {}

    List<Panel> swooshPanels();
}
