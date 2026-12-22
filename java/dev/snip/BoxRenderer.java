package dev.snip;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MappableRingBuffer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.util.ArrayList;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Draws translucent boxes (finder areas, ESP blocks, searched blocks) and see-through tracer lines,
 * all through walls. Every box that is drawn also gets a tracer. Based on the Fabric docs
 * "Rendering in the World" example for 1.21.11.
 */
public final class BoxRenderer {
    private BoxRenderer() {}

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("snip", "pipeline/overlay_through_walls"))
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .build());

    private static final ByteBufferBuilder ALLOCATOR = new ByteBufferBuilder(1 << 20);
    private static BufferBuilder buffer;

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static MappableRingBuffer vertexBuffer;

    private record Target(double x, double y, double z, float r, float g, float b) {}

    public static void register() {
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(BoxRenderer::onRender);
    }

    private static BufferBuilder buf() {
        if (buffer == null) {
            buffer = new BufferBuilder(ALLOCATOR, PIPELINE.getVertexFormatMode(), PIPELINE.getVertexFormat());
        }
        return buffer;
    }

    private static void onRender(WorldRenderContext context) {
        SnipConfig cfg = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        if (cfg == null || mc.player == null || mc.level == null) return;

        // Per-frame work: hotkeys and the freecam camera.
        Hotkeys.poll(mc, cfg);
        Freecam.frame(mc, cfg);
        Modules.zoomFrame(mc, cfg);
        Emotes.frame(mc, cfg);

        PoseStack matrices = context.matrices();
        Vec3 cam = context.worldState().cameraRenderState.pos;
        // Vertices are written relative to the camera (better float precision far from spawn).
        Matrix4fc pose = matrices.last().pose();

        float boxA = cfg.boxAlpha / 100f;
        List<Target> targets = new ArrayList<>();

        // finder areas
        for (Finder f : Finders.ALL) {
            if (!f.enabled) continue;
            int n = 0;
            for (Finder.Hit h : f.shown()) {
                if (n++ >= cfg.maxDraw) break;
                int rgb = f.colorFor(h);
                float r = ((rgb >> 16) & 255) / 255f, g = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
                if (cfg.showBoxes) {
                    if (h.column()) {
                        // whole chunk column, faint, so it can be seen from high up
                        box(pose, cam, h.x1(), h.y1(), h.z1(), h.x2() + 1, h.y2() + 1, h.z2() + 1, r, g, b, Math.min(boxA, 0.10f));
                        // the suspicious part, brighter
                        box(pose, cam, h.cx1() - 0.01, h.cy1() - 0.01, h.cz1() - 0.01,
                            h.cx2() + 1.01, h.cy2() + 1.01, h.cz2() + 1.01, r, g, b, Math.max(boxA, 0.35f));
                    } else {
                        box(pose, cam, h.x1(), h.y1(), h.z1(), h.x2() + 1, h.y2() + 1, h.z2() + 1, r, g, b, boxA);
                    }
                }
                if (f.tracer) targets.add(new Target(h.cx(), h.cy(), h.cz(), r, g, b));
            }
        }

        // ESP block outlines
        if (cfg.espEnabled) {
            float espA = Math.max(boxA, 0.35f);
            int n = 0;
            for (Esp.Entry e : Esp.entries()) {
                if (n++ >= cfg.maxDraw) break;
                float r = e.r() / 255f, g = e.g() / 255f, b = e.b() / 255f;
                box(pose, cam, e.x() - 0.002, e.y() - 0.002, e.z() - 0.002,
                    e.x() + 1.002, e.y() + 1.002, e.z() + 1.002, r, g, b, espA);
                if (cfg.espTracers) targets.add(new Target(e.x() + 0.5, e.y() + 0.5, e.z() + 0.5, r, g, b));
            }
        }

        // searched blocks (any block in the game)
        if (cfg.blockFinderEnabled) {
            float blockA = Math.max(boxA, 0.35f);
            int n = 0;
            for (BlockSearch.Pos p : BlockSearch.visible()) {
                if (n++ >= cfg.maxDraw) break;
                float r = ((p.rgb() >> 16) & 255) / 255f, g = ((p.rgb() >> 8) & 255) / 255f, b = (p.rgb() & 255) / 255f;
                box(pose, cam, p.x() - 0.002, p.y() - 0.002, p.z() - 0.002,
                    p.x() + 1.002, p.y() + 1.002, p.z() + 1.002, r, g, b, blockA);
                if (cfg.blockTracers) targets.add(new Target(p.x() + 0.5, p.y() + 0.5, p.z() + 0.5, r, g, b));
            }
        }

        // builder ghost: blocks that still need to be built
        if (cfg.builderGhost && Builder.hasPlan()) {
            int n = 0;
            for (Builder.Entry e : Builder.ghost()) {
                if (n++ >= cfg.maxDraw) break;
                int rgb = Builder.colorOf(e.block());
                float r = ((rgb >> 16) & 255) / 255f, g = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
                box(pose, cam, e.x() + 0.03, e.y() + 0.03, e.z() + 0.03, e.x() + 0.97, e.y() + 0.97, e.z() + 0.97, r, g, b, 0.22f);
            }
        }

        // recorded route and replay marker
        if (cfg.routeShow && Routes.current.size() > 1) {
            int step = Math.max(2, Routes.current.size() / 600);
            for (int i = 0; i < Routes.current.size(); i += step) {
                double[] pt = Routes.current.get(i);
                box(pose, cam, pt[0] - 0.07, pt[1] + 0.05, pt[2] - 0.07, pt[0] + 0.07, pt[1] + 0.19, pt[2] + 0.07, 0.3f, 0.9f, 1f, 0.55f);
            }
            double[] mk = Routes.marker();
            if (mk != null) {
                box(pose, cam, mk[0] - 0.3, mk[1], mk[2] - 0.3, mk[0] + 0.3, mk[1] + 1.8, mk[2] + 0.3, 1f, 0.9f, 0.2f, 0.4f);
                targets.add(new Target(mk[0], mk[1] + 0.9, mk[2], 1f, 0.9f, 0.2f));
            }
        }

        // waypoints
        if (cfg.wpShow && cfg.waypoints != null) {
            String dimNow = Modules.dimName(mc);
            for (SnipConfig.Wp wp : cfg.waypoints) {
                if (!wp.dim.equals(dimNow)) continue;
                box(pose, cam, wp.x - 0.35, wp.y, wp.z - 0.35, wp.x + 0.35, wp.y + 1.8, wp.z + 0.35, 0.3f, 1f, 0.5f, 0.35f);
                targets.add(new Target(wp.x, wp.y + 0.9, wp.z, 0.3f, 1f, 0.5f));
            }
        }

        // where you last died
        if (cfg.deathTracer && Modules.deathHere(mc, cfg)) {
            box(pose, cam, cfg.deathX - 0.4, cfg.deathY, cfg.deathZ - 0.4, cfg.deathX + 0.4, cfg.deathY + 1.8, cfg.deathZ + 0.4,
                1f, 0.25f, 0.25f, 0.35f);
            targets.add(new Target(cfg.deathX, cfg.deathY + 0.9, cfg.deathZ, 1f, 0.25f, 0.25f));
        }

        // tracers to every target that was collected
        if (cfg.tracers && !targets.isEmpty()) {
            tracers(pose, cam, mc, cfg, targets);
        }

        if (buffer != null) {
            drawThroughWalls(mc, PIPELINE);
        }
    }

    // ---------- geometry ----------

    private static void vert(Matrix4fc pose, double x, double y, double z, float r, float g, float b, float a) {
        buf().addVertex(pose, (float) x, (float) y, (float) z).setColor(r, g, b, a);
    }

    private static void box(Matrix4fc pose, Vec3 cam, double x1, double y1, double z1, double x2, double y2, double z2,
                            float r, float g, float b, float a) {
        double minX = x1 - cam.x, minY = y1 - cam.y, minZ = z1 - cam.z;
        double maxX = x2 - cam.x, maxY = y2 - cam.y, maxZ = z2 - cam.z;

        vert(pose, minX, minY, maxZ, r, g, b, a); vert(pose, maxX, minY, maxZ, r, g, b, a);
        vert(pose, maxX, maxY, maxZ, r, g, b, a); vert(pose, minX, maxY, maxZ, r, g, b, a);

        vert(pose, maxX, minY, minZ, r, g, b, a); vert(pose, minX, minY, minZ, r, g, b, a);
        vert(pose, minX, maxY, minZ, r, g, b, a); vert(pose, maxX, maxY, minZ, r, g, b, a);

        vert(pose, minX, minY, minZ, r, g, b, a); vert(pose, minX, minY, maxZ, r, g, b, a);
        vert(pose, minX, maxY, maxZ, r, g, b, a); vert(pose, minX, maxY, minZ, r, g, b, a);

        vert(pose, maxX, minY, maxZ, r, g, b, a); vert(pose, maxX, minY, minZ, r, g, b, a);
        vert(pose, maxX, maxY, minZ, r, g, b, a); vert(pose, maxX, maxY, maxZ, r, g, b, a);

        vert(pose, minX, maxY, maxZ, r, g, b, a); vert(pose, maxX, maxY, maxZ, r, g, b, a);
        vert(pose, maxX, maxY, minZ, r, g, b, a); vert(pose, minX, maxY, minZ, r, g, b, a);

        vert(pose, minX, minY, minZ, r, g, b, a); vert(pose, maxX, minY, minZ, r, g, b, a);
        vert(pose, maxX, minY, maxZ, r, g, b, a); vert(pose, minX, minY, maxZ, r, g, b, a);
    }

    /** Half-transparent ribbons from just in front of the crosshair to every target. */
    private static void tracers(Matrix4fc pose, Vec3 cam, Minecraft mc, SnipConfig cfg, List<Target> targets) {
        Vec3 look = mc.player.getLookAngle();
        double sx = look.x * 1.6, sy = look.y * 1.6 - 0.25, sz = look.z * 1.6;
        float alpha = cfg.tracerAlpha / 100f;
        double w0 = 0.006 * cfg.tracerWidth;

        for (Target t : targets) {
            double ex = t.x() - cam.x, ey = t.y() - cam.y, ez = t.z() - cam.z;
            double dx = ex - sx, dy = ey - sy, dz = ez - sz;

            // Perpendicular to both the line and the view direction, so the ribbon always faces you.
            double px = dy * sz - dz * sy;
            double py = dz * sx - dx * sz;
            double pz = dx * sy - dy * sx;
            double pl = Math.sqrt(px * px + py * py + pz * pz);
            if (pl < 1e-6) continue;
            px /= pl; py /= pl; pz /= pl;

            double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double w1 = w0 * Math.min(40.0, Math.max(1.0, len / 6.0));

            double ax = sx + px * w0, ay = sy + py * w0, az = sz + pz * w0;
            double bx = sx - px * w0, by = sy - py * w0, bz = sz - pz * w0;
            double cx = ex - px * w1, cy = ey - py * w1, cz = ez - pz * w1;
            double ddx = ex + px * w1, ddy = ey + py * w1, ddz = ez + pz * w1;

            float r = t.r(), g = t.g(), b = t.b();
            // both windings so it never gets culled
            vert(pose, ax, ay, az, r, g, b, alpha); vert(pose, bx, by, bz, r, g, b, alpha);
            vert(pose, cx, cy, cz, r, g, b, alpha); vert(pose, ddx, ddy, ddz, r, g, b, alpha);
            vert(pose, ddx, ddy, ddz, r, g, b, alpha); vert(pose, cx, cy, cz, r, g, b, alpha);
            vert(pose, bx, by, bz, r, g, b, alpha); vert(pose, ax, ay, az, r, g, b, alpha);
        }
    }

    // ---------- GPU upload / draw (from the Fabric docs example) ----------

    private static void drawThroughWalls(Minecraft client, RenderPipeline pipeline) {
        MeshData builtBuffer = buffer.buildOrThrow();
        MeshData.DrawState drawParameters = builtBuffer.drawState();
        VertexFormat format = drawParameters.format();

        GpuBuffer vertices = upload(drawParameters, format, builtBuffer);
        draw(client, pipeline, builtBuffer, drawParameters, vertices, format);

        vertexBuffer.rotate();
        buffer = null;
    }

    private static GpuBuffer upload(MeshData.DrawState drawParameters, VertexFormat format, MeshData builtBuffer) {
        int vertexBufferSize = drawParameters.vertexCount() * format.getVertexSize();

        if (vertexBuffer == null || vertexBuffer.size() < vertexBufferSize) {
            if (vertexBuffer != null) {
                vertexBuffer.close();
            }
            vertexBuffer = new MappableRingBuffer(() -> "snip overlay vertices", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_MAP_WRITE, vertexBufferSize);
        }

        CommandEncoder commandEncoder = RenderSystem.getDevice().createCommandEncoder();
        try (GpuBuffer.MappedView mappedView = commandEncoder.mapBuffer(vertexBuffer.currentBuffer().slice(0, builtBuffer.vertexBuffer().remaining()), false, true)) {
            MemoryUtil.memCopy(builtBuffer.vertexBuffer(), mappedView.data());
        }

        return vertexBuffer.currentBuffer();
    }

    private static void draw(Minecraft client, RenderPipeline pipeline, MeshData builtBuffer, MeshData.DrawState drawParameters, GpuBuffer vertices, VertexFormat format) {
        GpuBuffer indices;
        VertexFormat.IndexType indexType;

        if (pipeline.getVertexFormatMode() == VertexFormat.Mode.QUADS) {
            builtBuffer.sortQuads(ALLOCATOR, RenderSystem.getProjectionType().vertexSorting());
            indices = pipeline.getVertexFormat().uploadImmediateIndexBuffer(builtBuffer.indexBuffer());
            indexType = builtBuffer.drawState().indexType();
        } else {
            RenderSystem.AutoStorageIndexBuffer shapeIndexBuffer = RenderSystem.getSequentialBuffer(pipeline.getVertexFormatMode());
            indices = shapeIndexBuffer.getBuffer(drawParameters.indexCount());
            indexType = shapeIndexBuffer.type();
        }

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
            .writeTransform(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        try (RenderPass renderPass = RenderSystem.getDevice()
            .createCommandEncoder()
            .createRenderPass(() -> "snip overlay rendering", client.getMainRenderTarget().getColorTextureView(), OptionalInt.empty(), client.getMainRenderTarget().getDepthTextureView(), OptionalDouble.empty())) {
            renderPass.setPipeline(pipeline);

            RenderSystem.bindDefaultUniforms(renderPass);
            renderPass.setUniform("DynamicTransforms", dynamicTransforms);

            renderPass.setVertexBuffer(0, vertices);
            renderPass.setIndexBuffer(indices, indexType);

            renderPass.drawIndexed(0 / format.getVertexSize(), 0, drawParameters.indexCount(), 1);
        }

        builtBuffer.close();
    }
}
