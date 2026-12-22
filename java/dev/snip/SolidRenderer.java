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
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector4f;
import org.lwjgl.system.MemoryUtil;

import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Solid (depth tested) shapes in the world: the block outline and the 3D cosmetics.
 * Same drawing method as {@link BoxRenderer}, but things behind walls stay hidden.
 */
public final class SolidRenderer {
    private SolidRenderer() {}

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("snip", "pipeline/solid_depth"))
            .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
            .build());

    private static final ByteBufferBuilder ALLOCATOR = new ByteBufferBuilder(1 << 19);
    private static BufferBuilder buffer;
    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static MappableRingBuffer vertexBuffer;

    private static Matrix4fc pose;
    private static Vec3 cam;

    public static void register() {
        WorldRenderEvents.BEFORE_TRANSLUCENT.register(SolidRenderer::onRender);
    }

    private static BufferBuilder buf() {
        if (buffer == null) buffer = new BufferBuilder(ALLOCATOR, PIPELINE.getVertexFormatMode(), PIPELINE.getVertexFormat());
        return buffer;
    }

    private static void onRender(WorldRenderContext context) {
        SnipConfig cfg = SnipClient.config;
        Minecraft mc = Minecraft.getInstance();
        if (cfg == null || mc.player == null || mc.level == null) return;
        PoseStack matrices = context.matrices();
        cam = context.worldState().cameraRenderState.pos;
        pose = matrices.last().pose();
        float pt = mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);

        try {
            if (cfg.boOn) outline(mc, cfg);
            if (cfg.cos3d) Cosmetics3D.draw(mc, cfg, pt);
        } catch (Throwable ignored) {
        }
        if (buffer != null) flush(mc);
    }

    // ---------- shapes ----------

    private static void vert(double x, double y, double z, float r, float g, float b, float a) {
        buf().addVertex(pose, (float) (x - cam.x), (float) (y - cam.y), (float) (z - cam.z)).setColor(r, g, b, a);
    }

    private static void quad(Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, float r, float g, float b, float a) {
        vert(p1.x, p1.y, p1.z, r, g, b, a);
        vert(p2.x, p2.y, p2.z, r, g, b, a);
        vert(p3.x, p3.y, p3.z, r, g, b, a);
        vert(p4.x, p4.y, p4.z, r, g, b, a);
    }

    /** Axis aligned box. */
    public static void abox(double x1, double y1, double z1, double x2, double y2, double z2, float r, float g, float b, float a) {
        Vec3 c = new Vec3((x1 + x2) / 2, (y1 + y2) / 2, (z1 + z2) / 2);
        Vec3 L = new Vec3(1, 0, 0), U = new Vec3(0, 1, 0), F = new Vec3(0, 0, 1);
        obox(c, L, U, F, (x2 - x1) / 2, (y2 - y1) / 2, (z2 - z1) / 2, r, g, b, a, false);
    }

    /**
     * Box with its own axes: L (left), U (up) and F (forward) must form a right handed set (L x U = F).
     * Each side gets a slightly different brightness so shapes look 3D without lighting.
     */
    public static void obox(Vec3 c, Vec3 L, Vec3 U, Vec3 F, double hx, double hy, double hz,
                            float r, float g, float b, float a, boolean shade) {
        Vec3[] k = new Vec3[8];
        for (int i = 0; i < 8; i++) {
            double sx = (i & 1) == 0 ? -hx : hx, sy = (i & 2) == 0 ? -hy : hy, sz = (i & 4) == 0 ? -hz : hz;
            k[i] = new Vec3(c.x + L.x * sx + U.x * sy + F.x * sz, c.y + L.y * sx + U.y * sy + F.y * sz, c.z + L.z * sx + U.z * sy + F.z * sz);
        }
        // corner index bits: x=1, y=2, z=4 (0 = min, 1 = max)
        float fr = shade ? 0.82f : 1f, sd = shade ? 0.68f : 1f, bt = shade ? 0.5f : 1f, tp = 1f;
        quad(k[4], k[5], k[7], k[6], r * fr, g * fr, b * fr, a); // z max
        quad(k[1], k[0], k[2], k[3], r * fr * 0.9f, g * fr * 0.9f, b * fr * 0.9f, a); // z min
        quad(k[0], k[4], k[6], k[2], r * sd, g * sd, b * sd, a); // x min
        quad(k[5], k[1], k[3], k[7], r * sd, g * sd, b * sd, a); // x max
        quad(k[6], k[7], k[3], k[2], r * tp, g * tp, b * tp, a); // y max
        quad(k[0], k[1], k[5], k[4], r * bt, g * bt, b * bt, a); // y min
    }

    // ---------- block outline ----------

    private static void outline(Minecraft mc, SnipConfig cfg) {
        if (!(mc.hitResult instanceof BlockHitResult bh) || mc.hitResult.getType() != HitResult.Type.BLOCK) return;
        BlockPos bp = bh.getBlockPos();
        var shape = mc.level.getBlockState(bp).getShape(mc.level, bp);
        if (shape.isEmpty()) return;
        long now = System.currentTimeMillis();
        int rgb = cfg.boRainbow ? Colors.rainbow(now, 3, 0f) : cfg.boColor;
        float r = ((rgb >> 16) & 255) / 255f, g = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
        float a = cfg.boAlpha / 100f;
        if (cfg.boPulse) a *= 0.55f + 0.45f * (float) Math.sin(now / 220.0);
        double t = 0.0025 * Math.max(1, cfg.boThick);
        double e = 0.003;
        for (AABB bb : shape.toAabbs()) {
            double x1 = bp.getX() + bb.minX - e, y1 = bp.getY() + bb.minY - e, z1 = bp.getZ() + bb.minZ - e;
            double x2 = bp.getX() + bb.maxX + e, y2 = bp.getY() + bb.maxY + e, z2 = bp.getZ() + bb.maxZ + e;
            if (cfg.boStyle != 0) abox(x1, y1, z1, x2, y2, z2, r, g, b, a * (cfg.boStyle == 2 ? 0.35f : 0.6f));
            if (cfg.boStyle != 1) {
                float ea = Math.min(1f, a * 1.4f);
                for (int i = 0; i < 2; i++) {
                    double y = i == 0 ? y1 : y2;
                    for (int j = 0; j < 2; j++) {
                        double z = j == 0 ? z1 : z2;
                        abox(x1 - t, y - t, z - t, x2 + t, y + t, z + t, r, g, b, ea);
                    }
                }
                for (int i = 0; i < 2; i++) {
                    double x = i == 0 ? x1 : x2;
                    for (int j = 0; j < 2; j++) {
                        double z = j == 0 ? z1 : z2;
                        abox(x - t, y1 - t, z - t, x + t, y2 + t, z + t, r, g, b, ea);
                    }
                }
                for (int i = 0; i < 2; i++) {
                    double x = i == 0 ? x1 : x2;
                    for (int j = 0; j < 2; j++) {
                        double y = j == 0 ? y1 : y2;
                        abox(x - t, y - t, z1 - t, x + t, y + t, z2 + t, r, g, b, ea);
                    }
                }
            }
        }
    }

    // ---------- draw (same steps as BoxRenderer) ----------

    private static void flush(Minecraft client) {
        MeshData built = buffer.buildOrThrow();
        MeshData.DrawState params = built.drawState();
        VertexFormat format = params.format();
        int size = params.vertexCount() * format.getVertexSize();
        if (vertexBuffer == null || vertexBuffer.size() < size) {
            if (vertexBuffer != null) vertexBuffer.close();
            vertexBuffer = new MappableRingBuffer(() -> "snip solid vertices", GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_MAP_WRITE, size);
        }
        CommandEncoder enc = RenderSystem.getDevice().createCommandEncoder();
        try (GpuBuffer.MappedView view = enc.mapBuffer(vertexBuffer.currentBuffer().slice(0, built.vertexBuffer().remaining()), false, true)) {
            MemoryUtil.memCopy(built.vertexBuffer(), view.data());
        }
        GpuBuffer vertices = vertexBuffer.currentBuffer();

        built.sortQuads(ALLOCATOR, RenderSystem.getProjectionType().vertexSorting());
        GpuBuffer indices = PIPELINE.getVertexFormat().uploadImmediateIndexBuffer(built.indexBuffer());
        VertexFormat.IndexType indexType = built.drawState().indexType();

        GpuBufferSlice dyn = RenderSystem.getDynamicUniforms()
            .writeTransform(RenderSystem.getModelViewMatrix(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder().createRenderPass(() -> "snip solid rendering",
            client.getMainRenderTarget().getColorTextureView(), OptionalInt.empty(),
            client.getMainRenderTarget().getDepthTextureView(), OptionalDouble.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("DynamicTransforms", dyn);
            pass.setVertexBuffer(0, vertices);
            pass.setIndexBuffer(indices, indexType);
            pass.drawIndexed(0, 0, params.indexCount(), 1);
        }
        built.close();
        vertexBuffer.rotate();
        buffer = null;
    }
}
