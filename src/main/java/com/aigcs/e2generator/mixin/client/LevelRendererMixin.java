package com.aigcs.e2generator.mixin.client;

import com.aigcs.e2generator.ClientConfig;
import com.aigcs.e2generator.client.sky.CelestialOrbits;
import com.aigcs.e2generator.client.sky.SkyVisualSettings;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;

import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.resources.ResourceLocation;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 原版天空的日月缩放、轨道倾斜与独立公转。
 * <p>
 * 太阳保持原版的一天一圈；月亮在绘制前追加一个独立轨道旋转，
 * 因此日月不再被强制放在相对 180° 的位置。月亮仍然在太阳之后绘制，
 * 所以新月对齐时月亮图层会覆盖太阳，形成日食；
 * 满月对齐时对月亮应用暗红色调，形成月食。
 * <p>
 * 只在 {@code DimensionSpecialEffects.SkyType.NORMAL} 且使用原版天空时生效；
 * Ad Astra 等自定义天空由对应的兼容 Mixin 处理。
 */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {

    @Shadow
    private ClientLevel level;

    /** 是否已经为当前帧保存了月亮轨道变换。 */
    @Unique
    private boolean spherical$orbitPushed;

    /** 月亮绘制前缓存的原始天空矩阵，绘制结束后恢复。 */
    @Unique
    private Matrix4f spherical$savedCelestialMatrix;

    /** 原版太阳四边形半边长 30。 */
    @ModifyConstant(method = "renderSky", constant = @Constant(floatValue = 30.0F), require = 0)
    private float spherical$sunTextureScale(float original) {
        return original * ClientConfig.SUN_TEXTURE_SCALE.get().floatValue();
    }

    /** 原版月亮四边形半边长 20。 */
    @ModifyConstant(method = "renderSky", constant = @Constant(floatValue = 20.0F), require = 0)
    private float spherical$moonTextureScale(float original) {
        return original * ClientConfig.MOON_TEXTURE_SCALE.get().floatValue();
    }

    /**
     * 在原版日月围绕 X 轴旋转之后追加 Z 轴倾斜。
     * <p>
     * {@code renderSky} 中共有 5 次 {@code Axis.rotationDegrees(...)} 调用：
     * 日出光晕 3 次、日月轨道 Y 轴 1 次、日月轨道 X 轴 1 次；这里取最后一个，
     * 因此只倾斜日月轨道，不影响天空盒与日出光晕。
     */
    @Redirect(method = "renderSky", at = @At(value = "INVOKE", target = "Lcom/mojang/math/Axis;rotationDegrees(F)Lorg/joml/Quaternionf;", ordinal = 4), require = 0)
    private Quaternionf spherical$tiltCelestialPath(Axis axis, float degrees) {
        Quaternionf rotation = axis.rotationDegrees(degrees);
        double tilt = SkyVisualSettings.tiltDegrees();
        if (tilt != 0.0) {
            rotation.mul(Axis.ZP.rotationDegrees((float) tilt));
        }
        return rotation;
    }

    /** 独立轨道下改用计算出的月相纹理。 */
    @Redirect(method = "renderSky", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/ClientLevel;getMoonPhase()I"), require = 0)
    private int spherical$moonPhase(ClientLevel level) {
        return CelestialOrbits.moonPhase(level, 0.0F);
    }

    /**
     * 太阳绘制完成之后、月亮绘制之前：
     * <ul>
     * <li>压入月亮独立轨道所需的额外旋转；</li>
     * <li>日食时在太阳位置叠加一个暗色圆盘；</li>
     * <li>月食时给月亮设置暗红色调。</li>
     * </ul>
     * 月亮仍然在太阳之后绘制，因此图层优先级天然满足“月球在太阳之上”。
     */
    @Inject(method = "renderSky", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V", ordinal = 1, shift = At.Shift.AFTER), require = 0)
    private void spherical$afterSun(Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick,
            Camera camera, boolean isFoggy, Runnable skyFogSetup, CallbackInfo ci,
            @Local(ordinal = 0) PoseStack poseStack) {
        if (!CelestialOrbits.enabled()) {
            return;
        }
        // 原版在太阳绘制之前就缓存了 matrix4f1 = posestack.last().pose()，
        // 月亮顶点会继续使用这个 Matrix4f 引用。因此这里必须原地修改矩阵，
        // 不能 pushPose（push 后的矩阵不会被 matrix4f1 引用）。
        Matrix4f celestialMatrix = poseStack.last().pose();
        if (this.spherical$savedCelestialMatrix == null) {
            this.spherical$savedCelestialMatrix = new Matrix4f();
        }
        this.spherical$savedCelestialMatrix.set(celestialMatrix);
        this.spherical$orbitPushed = true;

        if (CelestialOrbits.eclipseEffects()) {
            float solarEclipse = CelestialOrbits.solarEclipseFactor(this.level, partialTick);
            if (solarEclipse > 0.0F) {
                this.spherical$drawSolarEclipse(poseStack, solarEclipse);
            }
        }

        celestialMatrix.rotate(Axis.XP.rotationDegrees(CelestialOrbits.moonDelta(this.level, partialTick)));

        float[] tint = CelestialOrbits.moonTint(this.level, partialTick);
        float alpha = 1.0F - this.level.getRainLevel(partialTick);
        RenderSystem.setShaderColor(tint[0], tint[1], tint[2], alpha);
    }

    /** 月亮绘制完成后恢复姿态与颜色。 */
    @Inject(method = "renderSky", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/BufferUploader;drawWithShader(Lcom/mojang/blaze3d/vertex/MeshData;)V", ordinal = 2, shift = At.Shift.AFTER), require = 0)
    private void spherical$afterMoon(Matrix4f frustumMatrix, Matrix4f projectionMatrix, float partialTick,
            Camera camera, boolean isFoggy, Runnable skyFogSetup, CallbackInfo ci,
            @Local(ordinal = 0) PoseStack poseStack) {
        if (!this.spherical$orbitPushed) {
            return;
        }
        this.spherical$orbitPushed = false;
        if (this.spherical$savedCelestialMatrix != null) {
            poseStack.last().pose().set(this.spherical$savedCelestialMatrix);
        }
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F - this.level.getRainLevel(partialTick));
    }

    /**
     * 用一个与月亮大小相同的暗色四边形模拟日食本影。
     * 当前姿态处于太阳轨道平面，因此 y=100 与太阳四边形重合。
     */
    @Unique
    private void spherical$drawSolarEclipse(PoseStack poseStack, float factor) {
        float size = 20.0F * ClientConfig.MOON_TEXTURE_SCALE.get().floatValue();
        Tesselator tesselator = Tesselator.getInstance();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, ResourceLocation.withDefaultNamespace("textures/environment/sun.png"));
        RenderSystem.setShaderColor(0.0F, 0.0F, 0.0F, 0.85F * factor);

        Matrix4f matrix = poseStack.last().pose();
        BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        buffer.addVertex(matrix, -size, 100.0F, -size).setUv(0.0F, 0.0F);
        buffer.addVertex(matrix, size, 100.0F, -size).setUv(1.0F, 0.0F);
        buffer.addVertex(matrix, size, 100.0F, size).setUv(1.0F, 1.0F);
        buffer.addVertex(matrix, -size, 100.0F, size).setUv(0.0F, 1.0F);
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }
}
