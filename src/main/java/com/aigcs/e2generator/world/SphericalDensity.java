package com.aigcs.e2generator.world;

import javax.annotation.Nullable;

import com.aigcs.e2generator.core.WorldShape;
import com.mojang.serialization.MapCodec;

import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * 把密度函数的采样坐标适配到弯曲的球面上。
 * <p>
 * 该包装器做两件事：
 * <ol>
 * <li><b>投影拉伸</b>：按 Equal Earth 投影在当前位置的经向/纬向比例缩放
 * {@code x}/{@code z}，让高纬度地形在物理空间中的比例与赤道一致；</li>
 * <li><b>接缝/极线连续性</b>：在接缝与极线附近，把原始采样点与镜像采样点
 * 按平滑权重混合，使跨边界的地形与群系不再突然切断。</li>
 * </ol>
 * 包装器只会在 {@link WorldShape#needsSamplingWarp()} 为真时安装。
 * <p>
 * 该对象不可变，可安全用于 c2me 等并行生成线程。
 */
public final class SphericalDensity implements DensityFunction {

    /**
     * 防止同一线程上嵌套的包装器重复变换坐标（例如路由器字段与插值器
     * 填充函数同时被包装时）。使用数组保存深度，兼容嵌套调用。
     */
    private static final ThreadLocal<int[]> WARP_DEPTH = ThreadLocal.withInitial(() -> new int[1]);

    private final DensityFunction delegate;
    private final WorldShape shape;

    public SphericalDensity(DensityFunction delegate, WorldShape shape) {
        this.delegate = delegate;
        this.shape = shape;
    }

    /** 按需包装；不需要采样变换时直接返回原函数。 */
    public static DensityFunction wrap(@Nullable DensityFunction delegate, @Nullable WorldShape shape) {
        if (delegate == null || shape == null || !shape.needsSamplingWarp()) {
            return delegate;
        }
        return new SphericalDensity(delegate, shape);
    }

    public DensityFunction delegate() {
        return this.delegate;
    }

    public WorldShape shape() {
        return this.shape;
    }

    @Override
    public double compute(FunctionContext context) {
        return sample(this.delegate, this.shape, context.blockX(), context.blockY(), context.blockZ());
    }

    @Override
    public void fillArray(double[] array, ContextProvider contextProvider) {
        // 坐标变换是非线性的，无法复用原函数的 fillArray 快路径；
        // 这里逐点计算，保证每个采样点都使用正确的投影/镜像坐标。
        int[] depth = WARP_DEPTH.get();
        boolean outermost = depth[0] == 0;
        if (outermost) {
            depth[0]++;
        }
        try {
            for (int i = 0; i < array.length; i++) {
                DensityFunction.FunctionContext context = contextProvider.forIndex(i);
                array[i] = outermost
                        ? sampleInternal(this.delegate, this.shape,
                                context.blockX(), context.blockY(), context.blockZ())
                        : this.delegate.compute(context);
            }
        } finally {
            if (outermost) {
                depth[0]--;
                if (depth[0] == 0) {
                    WARP_DEPTH.remove();
                }
            }
        }
    }

    @Override
    public DensityFunction mapAll(Visitor visitor) {
        return visitor.apply(new SphericalDensity(this.delegate.mapAll(visitor), this.shape));
    }

    @Override
    public double minValue() {
        return this.delegate.minValue();
    }

    @Override
    public double maxValue() {
        return this.delegate.maxValue();
    }

    /**
     * 该包装器只存在于运行时，永远不会被序列化到世界生成设置里。
     */
    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return KeyDispatchDataCodec.of(MapCodec.unit(this));
    }

    /**
     * 在给定方块坐标处采样（含投影拉伸与接缝/极线混合）。
     * 群系气候采样也使用该入口，保证地形与群系看到同一个坐标变换。
     */
    public static double sample(DensityFunction delegate, WorldShape shape, int x, int y, int z) {
        int[] depth = WARP_DEPTH.get();
        if (depth[0] > 0) {
            // 已经在外层包装器里完成坐标变换：直接按传入坐标求值，避免二次拉伸。
            return delegate.compute(new DensityFunction.SinglePointContext(x, y, z));
        }
        depth[0]++;
        try {
            return sampleInternal(delegate, shape, x, y, z);
        } finally {
            depth[0]--;
            if (depth[0] == 0) {
                WARP_DEPTH.remove();
            }
        }
    }

    private static double sampleInternal(DensityFunction delegate, WorldShape shape, int x, int y, int z) {
        double canonicalZ = shape.canonicalZ(z);
        double canonicalX = shape.canonicalX(x, z);
        double seamWeight = shape.seamBlendWeight(canonicalX, canonicalZ);
        double poleWeight = shape.poleBlendWeight(canonicalZ);
        double poleX = poleWeight > 0.0 ? shape.poleMirrorX(canonicalX) : canonicalX;
        if (poleWeight > 0.0) {
            // 让接缝权重在极点镜像 x -> x + 半周下保持对称，
            // 否则接缝与极线相交的角落会出现微小断层。
            seamWeight = Math.max(seamWeight, shape.seamBlendWeight(poleX, canonicalZ));
        }

        double scaleX = shape.samplingScaleX(canonicalZ);
        double scaleZ = shape.samplingScaleZ(canonicalZ);
        double equator = shape.equatorZ();
        int warpedZ = (int) Math.round(
                equator + (shape.reflectPoleZ(canonicalZ) - equator) * scaleZ);

        if (seamWeight <= 0.0 && poleWeight <= 0.0) {
            return sampleWarped(delegate, canonicalX, y, scaleX, warpedZ);
        }

        double seamMirrorX = -canonicalX;
        double poleSeamX = shape.poleMirrorX(seamMirrorX);

        // V(p) = (1-wp) * A(p) + wp * A(P p)
        // A(q) = (1-ws) * N(q) + ws * N(S q)
        // 该双线性形式在接缝处（ws = 0.5）与极线处（wp = 0.5）都严格连续。
        double base = sampleWarped(delegate, canonicalX, y, scaleX, warpedZ);
        if (seamWeight > 0.0) {
            double mirrored = sampleWarped(delegate, seamMirrorX, y, scaleX, warpedZ);
            base = lerp(base, mirrored, seamWeight);
        }
        if (poleWeight > 0.0) {
            double pole = sampleWarped(delegate, poleX, y, scaleX, warpedZ);
            if (seamWeight > 0.0) {
                double poleMirrored = sampleWarped(delegate, poleSeamX, y, scaleX, warpedZ);
                pole = lerp(pole, poleMirrored, seamWeight);
            }
            base = lerp(base, pole, poleWeight);
        }
        return base;
    }

    private static double sampleWarped(DensityFunction delegate, double x, int y,
            double scaleX, int warpedZ) {
        int warpedX = symmetricRound(x * scaleX);
        return delegate.compute(new DensityFunction.SinglePointContext(warpedX, y, warpedZ));
    }

    /** 关于 0 对称的取整：round(-a) == -round(a)，避免接缝两侧相差 1 格。 */
    private static int symmetricRound(double value) {
        return (int) Math.copySign(Math.floor(Math.abs(value) + 0.5), value);
    }

    private static double lerp(double from, double to, double delta) {
        return from + (to - from) * delta;
    }
}
