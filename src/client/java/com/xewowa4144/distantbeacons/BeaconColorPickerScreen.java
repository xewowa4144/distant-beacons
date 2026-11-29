package com.xewowa4144.distantbeacons;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** RGB color picker using three native Minecraft sliders. */
public final class BeaconColorPickerScreen extends Screen {
    private final Screen parent;
    private final java.util.function.IntConsumer callback;
    private int selectedColor;
    private RgbSlider redSlider;
    private RgbSlider greenSlider;
    private RgbSlider blueSlider;
    private boolean initializing = true;

    public BeaconColorPickerScreen(Screen parent, int initial, java.util.function.IntConsumer callback) {
        super(Component.literal("Pick a color"));
        this.parent = parent;
        this.callback = callback;
        this.selectedColor = initial & 0xFFFFFF;
    }

    @Override
    protected void init() {
        int center = width / 2;
        int top = blockTop();
        int sliderWidth = Math.min(300, width - 60);
        int sliderX = center - sliderWidth / 2;

        redSlider = new RgbSlider(sliderX, top + SLIDERS, sliderWidth, "Red", (selectedColor >> 16) & 255, 0xFFFF5555);
        greenSlider = new RgbSlider(sliderX, top + SLIDERS + SLIDER_STEP, sliderWidth, "Green", (selectedColor >> 8) & 255, 0xFF55FF55);
        blueSlider = new RgbSlider(sliderX, top + SLIDERS + SLIDER_STEP * 2, sliderWidth, "Blue", selectedColor & 255, 0xFF5599FF);
        addRenderableWidget(redSlider);
        addRenderableWidget(greenSlider);
        addRenderableWidget(blueSlider);
        initializing = false;

        int buttonsY = top + BUTTONS;
        addRenderableWidget(Button.builder(Component.literal("Apply"), button -> {
            callback.accept(selectedColor);
            minecraft.gui.setScreen(parent);
        }).bounds(center + 5, buttonsY, 90, 20).build());
        addRenderableWidget(Button.builder(Component.literal("Cancel"), button -> minecraft.gui.setScreen(parent))
                .bounds(center - 95, buttonsY, 90, 20).build());
    }

    // One vertical stack, centred, with fixed gaps so nothing overlaps at any GUI scale
    // (the smallest screen Minecraft allows is 240 tall; the stack is 182 tall).
    private static final int PREVIEW = 14;   // colour block, 24 tall
    private static final int HEX = 44;       // hex code, below the block
    private static final int HINT = 58;      // description line
    private static final int SLIDERS = 74;   // first slider
    private static final int SLIDER_STEP = 28;
    private static final int BUTTONS = 162;
    private static final int STACK_HEIGHT = 182;

    private int blockTop() {
        return Math.max(8, (height - STACK_HEIGHT) / 2);
    }

    private void updateColor() {
        if (initializing || redSlider == null || greenSlider == null || blueSlider == null) return;
        selectedColor = (redSlider.channelValue() << 16)
                | (greenSlider.channelValue() << 8)
                | blueSlider.channelValue();
    }

    private final class RgbSlider extends AbstractSliderButton {
        private final String channel;
        private final int accent;

        private RgbSlider(int x, int y, int width, String channel, int initial, int accent) {
            super(x, y, width, 20, Component.empty(), initial / 255.0);
            this.channel = channel;
            this.accent = accent;
            updateMessage();
        }

        private int channelValue() {
            return Math.max(0, Math.min(255, (int) Math.round(value * 255.0)));
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(channel + ": " + channelValue()));
        }

        @Override
        protected void applyValue() {
            updateColor();
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        int center = width / 2;
        int top = blockTop();
        graphics.centeredText(font, title, center, top, 0xFFFFFFFF);

        int previewX = center - 76;
        int previewY = top + PREVIEW;
        graphics.fill(previewX, previewY, previewX + 152, previewY + 24, 0xFF202020);
        graphics.fill(previewX + 2, previewY + 2, previewX + 150, previewY + 22, 0xFF000000 | selectedColor);
        graphics.centeredText(font, Component.literal(String.format("#%06X", selectedColor)), center, top + HEX, 0xFFFFFFFF);
        graphics.centeredText(font, Component.literal("Adjust the red, green and blue channels"), center, top + HINT, 0xFFAAAAAA);
    }

    @Override
    public void onClose() {
        if (minecraft != null) minecraft.gui.setScreen(parent);
    }
}