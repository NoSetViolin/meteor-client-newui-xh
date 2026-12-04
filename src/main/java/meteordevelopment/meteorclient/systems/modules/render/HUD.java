/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */

package meteordevelopment.meteorclient.systems.modules.render;

import meteordevelopment.meteorclient.events.render.Render2DEvent;
import meteordevelopment.meteorclient.gui.renderer.ActiveModulesOverlay;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.orbit.EventHandler;

public class HUD extends Module {
    private final ActiveModulesOverlay overlay = new ActiveModulesOverlay();

    public HUD() {
        super(Categories.Render, "HUD", "Displays enabled modules from shortest to longest in the top-left corner.");
    }

    @Override
    public void onDeactivate() {
        overlay.close();
    }

    @EventHandler
    private void onRender(Render2DEvent event) {
        overlay.render(event.graphics);
    }
}
