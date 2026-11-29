package com.xewowa4144.distantbeacons;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.function.Consumer;

/** Small screen for giving a beacon a name. An empty name removes it. */
public final class BeaconNameScreen extends Screen {
    private final Screen parent;
    private final Consumer<String> onApply;

    // Kept so typed text survives a window resize.
    private String text;
    private EditBox nameBox;

    public BeaconNameScreen(Screen parent, String current, Consumer<String> onApply) {
        super(Component.literal("Name this beacon"));
        this.parent = parent;
        this.onApply = onApply;
        this.text = current;
    }

    @Override
    protected void init() {
        int center = width / 2;
        int top = Math.max(50, height / 2 - 40);

        nameBox = new EditBox(font, center - 110, top, 220, 20, Component.literal("Name"));
        nameBox.setMaxLength(ClientBeaconStorage.MAX_NAME_LENGTH);
        nameBox.setHint(Component.literal("Name"));
        nameBox.setValue(text);
        nameBox.setResponder(value -> text = value);
        addRenderableWidget(nameBox);
        setFocused(nameBox);

        int buttonsY = top + 34;
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> onClose())
            .bounds(center - 110, buttonsY, 70, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Clear"), button -> {
                onApply.accept("");
                onClose();
            })
            .bounds(center - 35, buttonsY, 70, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Apply"), button -> {
                onApply.accept(nameBox.getValue());
                onClose();
            })
            .bounds(center + 40, buttonsY, 70, 20).build());
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int top = Math.max(50, height / 2 - 40);
        graphics.centeredText(font, title, width / 2, top - 22, 0xFFFFFFFF);
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.gui.setScreen(parent);
    }
}