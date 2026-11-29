package com.xewowa4144.distantbeacons;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Small screen for changing the X, Y and Z coordinates of a manual (fake) beam. */
public final class BeaconCoordinatesScreen extends Screen {
    /** Applies the new coordinates. Returns an error message to show, or null on success. */
    public interface Applier {
        String apply(int x, int y, int z);
    }

    private final Screen parent;
    private final Applier applier;

    // Kept so typed text survives a window resize.
    private String textX, textY, textZ;

    private EditBox xBox, yBox, zBox;
    private Component error;

    public BeaconCoordinatesScreen(Screen parent, int x, int y, int z, Applier applier) {
        super(Component.literal("Edit beam coordinates"));
        this.parent = parent;
        this.applier = applier;
        this.textX = Integer.toString(x);
        this.textY = Integer.toString(y);
        this.textZ = Integer.toString(z);
    }

    @Override
    protected void init() {
        int center = width / 2;
        int top = Math.max(50, height / 2 - 55);

        xBox = box(center - 50, top, "X", textX, value -> textX = value);
        yBox = box(center - 50, top + 28, "Y", textY, value -> textY = value);
        zBox = box(center - 50, top + 56, "Z", textZ, value -> textZ = value);
        addRenderableWidget(xBox);
        addRenderableWidget(yBox);
        addRenderableWidget(zBox);
        setFocused(xBox);

        int buttonsY = top + 96;
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> onClose())
            .bounds(center - 95, buttonsY, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Apply"), button -> apply())
            .bounds(center + 5, buttonsY, 90, 20).build());
    }

    private EditBox box(int x, int y, String name, String text, java.util.function.Consumer<String> onChange) {
        EditBox box = new EditBox(font, x, y, 100, 20, Component.literal(name));
        box.setHint(Component.literal(name));
        box.setValue(text);
        box.setResponder(onChange);
        return box;
    }

    private void apply() {
        int x, y, z;
        try {
            x = Integer.parseInt(xBox.getValue().trim());
            y = Integer.parseInt(yBox.getValue().trim());
            z = Integer.parseInt(zBox.getValue().trim());
        } catch (NumberFormatException e) {
            error = Component.literal("Enter whole numbers for X, Y and Z.");
            return;
        }

        String problem = applier.apply(x, y, z);
        if (problem != null) {
            error = Component.literal(problem);
            return;
        }
        onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int center = width / 2;
        int top = Math.max(50, height / 2 - 55);

        graphics.centeredText(font, title, center, top - 30, 0xFFFFFFFF);
        graphics.centeredText(font, Component.literal("X"), center - 62, top + 6, 0xFFFFFFFF);
        graphics.centeredText(font, Component.literal("Y"), center - 62, top + 34, 0xFFFFFFFF);
        graphics.centeredText(font, Component.literal("Z"), center - 62, top + 62, 0xFFFFFFFF);

        if (error != null) {
            graphics.centeredText(font, error, center, top + 84, 0xFFFF5555);
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.gui.setScreen(parent);
    }
}