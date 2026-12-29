package com.oliver.erydon.client.config;

import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;

/** Pre-rendered branding; one cached texture and one draw, only while a menu is visible. */
final class PortoriumLogo {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("erydon", "textures/gui/portorium_logo.png");
    private static final int FRAME_WIDTH = 256;
    private static final int FRAME_HEIGHT = 106;
    private static final int COLUMNS = 8;
    private static final int FRAME_COUNT = 120;
    private static final int TEXTURE_HEIGHT = 1590;

    private PortoriumLogo() { }

    static void draw(GuiGraphicsExtractor context, int centerX, int top, int availableWidth) {
        int height = Math.min(42, Math.max(1, availableWidth * FRAME_HEIGHT / FRAME_WIDTH));
        int width = Math.max(1, height * FRAME_WIDTH / FRAME_HEIGHT);
        int frame = (int) ((Util.getMillis() / 50L) % FRAME_COUNT);
        context.blit(GuiPipeline.TEXTURED, TEXTURE, centerX - width / 2, top, (float) ((frame % COLUMNS) * FRAME_WIDTH), (float) ((frame / COLUMNS) * FRAME_HEIGHT),
                    width, height, FRAME_WIDTH, FRAME_HEIGHT, FRAME_WIDTH * COLUMNS, TEXTURE_HEIGHT);
    }
}
