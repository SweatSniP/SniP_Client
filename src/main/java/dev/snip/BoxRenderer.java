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
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Draws translucent boxes (finder areas, ESP blocks) and see-through tracer lines, all through walls.
 * Based on the Fabric docs "Rendering in the World" example for 1.21.11.
 */
public final class BoxRenderer {
    private BoxRenderer() {}

    private static final int MAX_BOXES = 1400;

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("snip", "pipeline/overlay_through_walls"))
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .build());

    private static final ByteBufferBuilder ALLOCATOR = new ByteBufferBuilder(RenderType.SMALL_BUFFER_SIZE);
    private static BufferBuilder buffer;

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static MappableRingBuffer vertexBuffer;

    public static void register() {
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(BoxRenderer::onRender);
    }

    private static BufferBuilder buf() {
        if (buffer == null) {
            buffer = new BufferBuilder(ALLOCATOR, PIPELINE.getVertexFormatMode(), PIPELINE.getVertexFormat());
        }
        return buffer;
    }

    private record Target(Finder f, Finder.Hit h, double d) {}

    private static void onRender(WorldRenderContext context) {
        SnipConfig cfg = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        if (cfg == null || mc.player == null) return;

        PoseStack matrices = context.matrices();
        Vec3 cam = context.worldState().cameraRenderState.pos;
        // Vertices are written relative to the camera (better float precision far from spawn).
        Matrix4fc pose = matrices.last().pose();

        int boxes = 0;
        float boxA = cfg.boxAlpha / 100f;

        if (cfg.showBoxes) {
            for (Finder f : Finders.ALL) {
                if (!f.enabled) continue;
                for (Finder.Hit h : f.shown()) {
                    if (boxes >= MAX_BOXES) break;
                    box(pose, cam, h.x1(), h.y1(), h.z1(), h.x2() + 1, h.y2() + 1, h.z2() + 1,
                        f.r / 255f, f.g / 255f, f.b / 255f, boxA);
                    boxes++;
                }
            }
        }

        if (cfg.espEnabled) {
            float espA = Math.max(boxA, 0.35f);
            for (Esp.Entry e : Esp.entries()) {
                if (boxes >= MAX_BOXES) break;
                box(pose, cam, e.x() - 0.002, e.y() - 0.002, e.z() - 0.002,
                    e.x() + 1.002, e.y() + 1.002, e.z() + 1.002,
                    e.r() / 255f, e.g() / 255f, e.b() / 255f, espA);
                boxes++;
            }
        }

        if (cfg.tracers) {
            tracers(pose, cam, mc, cfg);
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

        // front (+z)
        vert(pose, minX, minY, maxZ, r, g, b, a); vert(pose, maxX, minY, maxZ, r, g, b, a);
        vert(pose, maxX, maxY, maxZ, r, g, b, a); vert(pose, minX, maxY, maxZ, r, g, b, a);
        // back (-z)
        vert(pose, maxX, minY, minZ, r, g, b, a); vert(pose, minX, minY, minZ, r, g, b, a);
        vert(pose, minX, maxY, minZ, r, g, b, a); vert(pose, maxX, maxY, minZ, r, g, b, a);
        // left (-x)
        vert(pose, minX, minY, minZ, r, g, b, a); vert(pose, minX, minY, maxZ, r, g, b, a);
        vert(pose, minX, maxY, maxZ, r, g, b, a); vert(pose, minX, maxY, minZ, r, g, b, a);
        // right (+x)
        vert(pose, maxX, minY, maxZ, r, g, b, a); vert(pose, maxX, minY, minZ, r, g, b, a);
        vert(pose, maxX, maxY, minZ, r, g, b, a); vert(pose, maxX, maxY, maxZ, r, g, b, a);
        // top
        vert(pose, minX, maxY, maxZ, r, g, b, a); vert(pose, maxX, maxY, maxZ, r, g, b, a);
        vert(pose, maxX, maxY, minZ, r, g, b, a); vert(pose, minX, maxY, minZ, r, g, b, a);
        // bottom
        vert(pose, minX, minY, minZ, r, g, b, a); vert(pose, maxX, minY, minZ, r, g, b, a);
        vert(pose, maxX, minY, maxZ, r, g, b, a); vert(pose, minX, minY, maxZ, r, g, b, a);
    }

    /** Half-transparent ribbon from just in front of the crosshair to the nearest finds. */
    private static void tracers(Matrix4fc pose, Vec3 cam, Minecraft mc, SnipConfig cfg) {
        List<Target> targets = new ArrayList<>();
        for (Finder f : Finders.ALL) {
            if (!f.enabled || !f.tracer) continue;
            for (Finder.Hit h : f.shown()) {
                double dx = h.cx() - cam.x, dy = h.cy() - cam.y, dz = h.cz() - cam.z;
                targets.add(new Target(f, h, dx * dx + dy * dy + dz * dz));
            }
        }
        if (targets.isEmpty()) return;
        targets.sort(Comparator.comparingDouble(Target::d));

        Vec3 look = mc.player.getLookAngle();
        double sx = look.x * 1.6, sy = look.y * 1.6 - 0.25, sz = look.z * 1.6;
        float alpha = cfg.tracerAlpha / 100f;
        double w0 = 0.006 * cfg.tracerWidth;

        int n = Math.min(cfg.tracerCount, targets.size());
        for (int i = 0; i < n; i++) {
            Target t = targets.get(i);
            double ex = t.h().cx() - cam.x, ey = t.h().cy() - cam.y, ez = t.h().cz() - cam.z;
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
            float r = t.f().r / 255f, g = t.f().g / 255f, b = t.f().b / 255f;

            double ax = sx + px * w0, ay = sy + py * w0, az = sz + pz * w0;
            double bx = sx - px * w0, by = sy - py * w0, bz = sz - pz * w0;
            double cx = ex - px * w1, cy = ey - py * w1, cz = ez - pz * w1;
            double ddx = ex + px * w1, ddy = ey + py * w1, ddz = ez + pz * w1;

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
