/** Stores server-supplied beacon beam data and renders it independently of normal beacon chunk rendering. */
package com.xewowa4144.distantbeacons;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BeaconRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class BeaconBeamRenderer {
    private static final Map<BeaconKey, BeaconBeamPayload> BEAMS = new ConcurrentHashMap<>();
    // Use Minecraft's POSITION_COLOR lightning pipeline for the custom beam.
    // Unlike entityCutout/entityTranslucent, this pipeline has no texture or
    // entity-lighting inputs, so Iris cannot apply entity texture/color logic
    // to the beacon RGB. It also remains a normal Minecraft RenderType.
    private BeaconBeamRenderer() {}

    public static void accept(BeaconBeamPayload payload) {
        BeaconKey key = new BeaconKey(payload.dimension(), payload.x(), payload.y(), payload.z());
        if (payload.active() && !payload.sections().isEmpty()) {
            BEAMS.put(key, payload);
        } else {
            BEAMS.remove(key);
        }
    }

    public static void remove(BeaconBeamPayload payload) {
        BEAMS.remove(new BeaconKey(payload.dimension(), payload.x(), payload.y(), payload.z()));
    }

    public static void clear() {
        BEAMS.clear();
    }

    /** Snapshot view used by the optional Voxy render pass. */
    public static java.util.Collection<BeaconBeamPayload> snapshot() {
        return BEAMS.values();
    }

    /**
     * Remote/custom beams are only needed outside the player's normal render
     * distance. Inside that range, Minecraft's real beacon block entity is
     * responsible for rendering the beam. Avoiding our remote submission here
     * also prevents Iris shader conflicts caused by drawing a second beacon over
     * the real one.
     */
    public static boolean isWithinPlayerRenderDistance(BeaconBeamPayload beam, double cameraX, double cameraZ) {
        Minecraft minecraft = Minecraft.getInstance();
        int renderDistanceChunks = minecraft.options.getEffectiveRenderDistance();
        double renderDistanceBlocks = renderDistanceChunks * 16.0D;

        double dx = beam.x() + 0.5D - cameraX;
        double dz = beam.z() + 0.5D - cameraZ;
        return dx * dx + dz * dz <= renderDistanceBlocks * renderDistanceBlocks;
    }

    public static void render(LevelRenderContext context) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.level == null || BEAMS.isEmpty()) {
            return;
        }

        boolean voxyRenderingActive = VoxySupport.isRenderingEnabled();
        boolean shadersActive = ShaderDetector.isShaderPackInUse();

        String currentDimension = minecraft.level.dimension().identifier().toString();
        var cameraPos = context.gameRenderer().mainCamera().position();
        PoseStack poseStack = context.poseStack();

        for (BeaconBeamPayload beam : BEAMS.values()) {
            boolean nearby = isWithinPlayerRenderDistance(beam, cameraPos.x, cameraPos.z);
            if (!beam.active() || !beam.dimension().equals(currentDimension)) {
                continue;
            }

            // Real Minecraft beacons use vanilla rendering at every distance when
            // shaders are disabled. This preserves vanilla beam color/alpha instead
            // of routing a real beacon through the distant custom geometry pipeline.
            // Fake/manual beacons have no block entity, so they need our fallback.
            boolean useVanillaBeam = beam.realBeam()
                ? (nearby || !shadersActive)
                : !shadersActive;

            // With Voxy + shaders, Voxy's own pass renders distant beams. Keep the
            // nearby path here: fake beams still need a client-side fallback.
            if (!nearby && voxyRenderingActive && shadersActive) {
                continue;
            }

            double dx = beam.x() + 0.5D - cameraPos.x;
            double dz = beam.z() + 0.5D - cameraPos.z;
            double horizontalDistance = Math.sqrt(dx * dx + dz * dz);
            float distantWidthScale = nearby ? 1.0F : Math.max(1.0F, Math.min(
                DistantBeaconsConfig.widthMax,
                (float) horizontalDistance / DistantBeaconsConfig.widthDivisor
            ));
            float solidRadius = BeaconRenderer.SOLID_BEAM_RADIUS * distantWidthScale;
            float glowRadius = BeaconRenderer.BEAM_GLOW_RADIUS * distantWidthScale;

            poseStack.pushPose();
            if (useVanillaBeam) {
                // BeaconRenderer supplies its own block-center offset.
                poseStack.translate(beam.x() - cameraPos.x,
                    beam.y() - cameraPos.y, beam.z() - cameraPos.z);
                submitVanillaBeam(context, poseStack, beam, minecraft.level.getGameTime(),
                    solidRadius, glowRadius);
            } else {
                // Custom geometry is required for fake beams under shaders, and
                // remains the distant fallback for shader-rendered beams.
                poseStack.translate(beam.x() + 0.5D - cameraPos.x,
                    beam.y() - cameraPos.y, beam.z() + 0.5D - cameraPos.z);
                context.submitNodeCollector().submitCustomGeometry(
                    poseStack,
                    RenderTypes.lightning(),
                    (pose, consumer) -> renderFakeBeam(pose, consumer, beam, solidRadius, glowRadius)
                );
            }
            poseStack.popPose();
        }
    }

    private static void submitVanillaBeam(LevelRenderContext context, PoseStack poseStack,
                                          BeaconBeamPayload beam, long gameTime,
                                          float solidRadius, float glowRadius) {
        int beamStart = 0;
        for (int i = 0; i < beam.sections().size(); i++) {
            BeaconBeamPayload.Section section = beam.sections().get(i);
            int height = i == beam.sections().size() - 1
                ? Math.max(1, Math.round(DistantBeaconsConfig.beamHeight) - beamStart)
                : Math.max(1, section.height());
            BeaconRenderer.submitBeaconBeam(
                poseStack,
                context.submitNodeCollector(),
                BeaconRenderer.BEAM_LOCATION,
                1.0F,
                (float) gameTime,
                beamStart,
                height,
                section.color(),
                solidRadius,
                glowRadius
            );
            beamStart += height;
        }

        int depth = Math.round(DistantBeaconsConfig.beamDepth);
        if (depth > 0 && !beam.sections().isEmpty()) {
            BeaconBeamPayload.Section section = beam.sections().get(beam.sections().size() - 1);
            poseStack.pushPose();
            poseStack.translate(0.0D, -depth, 0.0D);
            BeaconRenderer.submitBeaconBeam(
                poseStack,
                context.submitNodeCollector(),
                BeaconRenderer.BEAM_LOCATION,
                1.0F,
                (float) gameTime,
                0,
                depth,
                section.color(),
                solidRadius,
                glowRadius
            );
            poseStack.popPose();
        }
    }

    private static void renderFakeBeam(PoseStack.Pose pose, VertexConsumer consumer,
                                       BeaconBeamPayload beam, float solidRadius, float glowRadius) {
        int beamStart = 0;
        var sections = beam.sections();
        for (int i = 0; i < sections.size(); i++) {
            BeaconBeamPayload.Section section = sections.get(i);
            int height = section.height();
            if (i == sections.size() - 1) {
                height = Math.max(1, Math.round(DistantBeaconsConfig.beamHeight) - beamStart);
            }
            if (height <= 0) {
                continue;
            }

            int color = section.color();
            float r = ((color >> 16) & 0xFF) / 255.0F;
            float g = ((color >> 8) & 0xFF) / 255.0F;
            float b = (color & 0xFF) / 255.0F;
            float y0 = beamStart;
            float y1 = y0 + height;

            // The solid pass is the important part: it is a plain colored prism,
            // not a Minecraft beacon beam, so Iris cannot route it through the
            // special beacon-beam shader.
            writeBox(consumer, pose, y0, y1, solidRadius, r, g, b, 1.0F);
            beamStart += height;
        }

        int depth = Math.round(DistantBeaconsConfig.beamDepth);
        if (depth > 0 && !sections.isEmpty()) {
            int color = sections.get(sections.size() - 1).color();
            float r = ((color >> 16) & 0xFF) / 255.0F;
            float g = ((color >> 8) & 0xFF) / 255.0F;
            float b = (color & 0xFF) / 255.0F;
            writeBox(consumer, pose, -depth, 0.0F, glowRadius, r, g, b, 1.0F);
        }
    }

    private static void writeBox(VertexConsumer out, PoseStack.Pose pose,
                                 float y0, float y1, float radius,
                                 float r, float g, float b, float a) {
        writeQuad(out, pose,
            -radius, y0, -radius, radius, y0, -radius,
            radius, y1, -radius, -radius, y1, -radius, r, g, b, a);
        writeQuad(out, pose,
            radius, y0, radius, -radius, y0, radius,
            -radius, y1, radius, radius, y1, radius, r, g, b, a);
        writeQuad(out, pose,
            -radius, y0, radius, -radius, y0, -radius,
            -radius, y1, -radius, -radius, y1, radius, r, g, b, a);
        writeQuad(out, pose,
            radius, y0, -radius, radius, y0, radius,
            radius, y1, radius, radius, y1, -radius, r, g, b, a);
    }

    private static void writeQuad(VertexConsumer out, PoseStack.Pose pose,
                                  float ax, float ay, float az,
                                  float bx, float by, float bz,
                                  float cx, float cy, float cz,
                                  float dx, float dy, float dz,
                                  float r, float g, float b, float a) {
        // Reverse the previous inward-facing winding. The outward-facing
        // winding is required because the normal Minecraft render pipeline
        // performs back-face culling; otherwise only the far two walls show.
        vertex(out, pose, ax, ay, az, r, g, b, a, 0.0F, 0.0F);
        vertex(out, pose, cx, cy, cz, r, g, b, a, 1.0F, 1.0F);
        vertex(out, pose, bx, by, bz, r, g, b, a, 1.0F, 0.0F);
        vertex(out, pose, ax, ay, az, r, g, b, a, 0.0F, 0.0F);
        vertex(out, pose, dx, dy, dz, r, g, b, a, 0.0F, 1.0F);
        vertex(out, pose, cx, cy, cz, r, g, b, a, 1.0F, 1.0F);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose,
                               float x, float y, float z,
                               float r, float g, float b, float a,
                               float u, float v) {
        out.addVertex(pose, x, y, z)
            .setColor(
                Math.round(r * 255.0F),
                Math.round(g * 255.0F),
                Math.round(b * 255.0F),
                Math.round(a * 255.0F)
            );
    }

    private record BeaconKey(String dimension, int x, int y, int z) {}
}
