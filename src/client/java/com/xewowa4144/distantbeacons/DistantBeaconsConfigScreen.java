/** In-game Mod Menu screen for editing the renderer's existing numeric settings. */
package com.xewowa4144.distantbeacons;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.DoubleConsumer;

public final class DistantBeaconsConfigScreen extends Screen {
    private final Screen parent;

    private LinearSlider widthDivisor;
    private LinearSlider widthMax;
    private LinearSlider cullDistance;
    private LinearSlider beamHeight;
    private LinearSlider beamDepth;

    public DistantBeaconsConfigScreen(Screen parent) {
        super(Component.literal("Distant Beacons Configuration"));
        this.parent = parent;
    }

    @Override
    // Build the five linear sliders and the Done/Reset controls.
    protected void init() {
        int centerX = width / 2;
        // Always the compact layout: sliders sit close together (20px tall + 4px gap), and the
        // whole block is centred, so every option stays reachable at any GUI scale.
        int rowGap = 24;
        int contentHeight = 4 * rowGap + 70;
        int startY = Math.max(30, (height - contentHeight) / 2);
        int sliderWidth = Math.max(120, Math.min(360, width - 40));
        int sliderX = centerX - sliderWidth / 2;

        widthDivisor = slider(sliderX, startY, sliderWidth,
            "Width distance divisor", DistantBeaconsConfig.widthDivisor, 1, 256,
            value -> DistantBeaconsConfig.widthDivisor = (float) value);
        widthMax = slider(sliderX, startY + rowGap, sliderWidth,
            "Width maximum multiplier", DistantBeaconsConfig.widthMax, 1, 16384,
            value -> DistantBeaconsConfig.widthMax = (float) value);
        cullDistance = slider(sliderX, startY + rowGap * 2, sliderWidth,
            "Camera cull distance", DistantBeaconsConfig.cullDistance, 1024, 1048576,
            value -> DistantBeaconsConfig.cullDistance = (float) value);
        beamHeight = slider(sliderX, startY + rowGap * 3, sliderWidth,
            "Beam height", DistantBeaconsConfig.beamHeight, 2048, 2000000,
            value -> DistantBeaconsConfig.beamHeight = (float) value);
        beamDepth = slider(sliderX, startY + rowGap * 4, sliderWidth,
            "Beam depth", DistantBeaconsConfig.beamDepth, 0, 2000000,
            value -> DistantBeaconsConfig.beamDepth = (float) value);

        addRenderableWidget(widthDivisor);
        addRenderableWidget(widthMax);
        addRenderableWidget(cullDistance);
        addRenderableWidget(beamHeight);
        addRenderableWidget(beamDepth);

        int managerY = startY + rowGap * 4 + 24;
        int managerWidth = Math.min(210, width - 30);
        addRenderableWidget(Button.builder(Component.literal("Beacon Manager"), button -> minecraft.gui.setScreen(new BeaconManagerScreen(this)))
            .bounds(centerX - managerWidth / 2, managerY, managerWidth, 20).build());

        int buttonY = managerY + 26;
        int buttonWidth = Math.min(100, (width - 40) / 2);
        addRenderableWidget(Button.builder(Component.literal("Done"), button -> saveAndClose())
            .bounds(centerX - buttonWidth - 5, buttonY, buttonWidth, 20)
            .build());
        addRenderableWidget(Button.builder(Component.literal("Reset"), button -> resetFields())
            .bounds(centerX + 5, buttonY, buttonWidth, 20)
            .build());
    }

    // All settings use one shared linear slider implementation; only the range and target value differ.
    private LinearSlider slider(
        int x, int y, int width, String label, double initial,
        double min, double max, DoubleConsumer consumer
    ) {
        return new LinearSlider(x, y, width, label, initial, min, max, consumer);
    }

    private void resetFields() {
        DistantBeaconsConfig.reset();
        widthDivisor.setNumericValue(DistantBeaconsConfig.widthDivisor);
        widthMax.setNumericValue(DistantBeaconsConfig.widthMax);
        cullDistance.setNumericValue(DistantBeaconsConfig.cullDistance);
        beamHeight.setNumericValue(DistantBeaconsConfig.beamHeight);
        beamDepth.setNumericValue(DistantBeaconsConfig.beamDepth);
    }

    private void saveAndClose() {
        DistantBeaconsConfig.save();
        onClose();
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(graphics, mouseX, mouseY, partialTick);
        graphics.centeredText(font, title, width / 2, 18, 0xFFFFFFFF);

        // The two help lines show whenever there is room above the first slider, which is
        // also the case at GUI scale 4, as long as each line fits the window width.
        int startY = Math.max(30, (height - (4 * 24 + 70)) / 2);
        if (startY >= 52) {
            Component first = Component.literal("Lower divisor = thicker sooner • Higher maximum = thicker at extreme distance");
            Component second = Component.literal("Cull distance = visibility range • Height = above • Depth = below");
            if (font.width(first) + 8 <= width) {
                graphics.centeredText(font, first, width / 2, 30, 0xFFAAAAAA);
            }
            if (font.width(second) + 8 <= width) {
                graphics.centeredText(font, second, width / 2, 41, 0xFFAAAAAA);
            }
        }
    }

    @Override
    public void onClose() {
        if (minecraft != null) {
            minecraft.gui.setScreen(parent);
        }
    }

    private static final class LinearSlider extends AbstractSliderButton {
        private final String label;
        private final double min;
        private final double max;
        private final DoubleConsumer consumer;

        private LinearSlider(
            int x, int y, int width, String label, double initial,
            double min, double max, DoubleConsumer consumer
        ) {
            super(x, y, width, 20, Component.empty(), normalize(initial, min, max));
            this.label = label;
            this.min = min;
            this.max = max;
            this.consumer = consumer;
            setNumericValue(initial);
        }

        private static double normalize(double value, double min, double max) {
            double clamped = Math.max(min, Math.min(max, value));
            return (clamped - min) / (max - min);
        }

        // Convert the slider's normalized 0..1 value back into the configured numeric range.
        private double numericValue() {
            double normalized = Math.max(0.0D, Math.min(1.0D, value));
            return Math.round(min + normalized * (max - min));
        }

        private void setNumericValue(double numeric) {
            value = normalize(numeric, min, max);
            updateMessage();
            applyValue();
        }

        @Override
        protected void updateMessage() {
            setMessage(Component.literal(label + ": " + String.format(Locale.ROOT, "%,d", Math.round(numericValue()))));
        }

        @Override
        protected void applyValue() {
            consumer.accept(numericValue());
        }
    }
}