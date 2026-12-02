# Changelog

## 0.9.10

### 跨极点地形与群系连续性

- 新增 TFC 球面坐标规范化：`RegionGenerator#getOrCreateRegionPoint`、
  `RegionGenerator#getOrCreatePartitionPoint` 与 `RegionBiomeSource` 的
  `getBiomeExtensionNoRiver` / `getPartition` 在极线/接缝镜像带内自动把原始
  坐标投射到球面地图的规范位置。
- 极点外侧（即将被传送的区块）与传送目标现在读取同一份 TFC region 气候、
  降雨、地形高度与群系数据，修复“跨极点后新生成区块与现有区块形态差距巨大”
  以及群系突然从冰盖变成深海的问题。
- 河流/海岸分区同样规范化，跨极点时河流不会突然中断。
- 非 TFC 的 `NoiseBasedChunkGenerator` 继续使用已有的
  `SphericalDensity` / `SphericalClimate` 坐标映射；本次改动不改变原版
  世界生成路径。`SphericalClimate` 现在按 quart 单元中心投影后再取规范
  quart 原点，避免极点两侧在 0~3 格取整差异下选到不同群系。

### 跨极点玩家朝向

- 修复玩家跨极点传送后朝向没有翻转的问题。`ServerPlayer#teleportTo` 使用
  `RelativeMovement.ROTATION`，传送包发送的是相对当前朝向的增量；旧代码先修改
  服务端 yaw 再调用该方法，导致增量为 0，客户端仍保持原朝向。
- 玩家根实体现在通过 `ServerPlayerConnection#teleport(..., Set.of())` 发送绝对
  位置与绝对旋转；载具/其它实体保持原有传送逻辑，乘客的相对朝向仍同步旋转。

## 0.9.9

### 日月渲染修复

- **移除所有天体缩放**：删除 `sunTextureScale`、`moonTextureScale`、`celestialTextureScale`
  与相关 Mixin / 预设字段，太阳、月亮与其它天体一律使用原版 / 联动模组的原始渲染尺寸。
  旧版 `config/e2generator-sky-presets.json` 中的缩放字段会被自动忽略。
- **TFC 日月纬度**：新增 `SolarCalculatorMixin`（`e2generator.tfc.mixins.json`），把
  TFC `SolarCalculator#getLatitude(int, float)` 与 `getInNorthernHemisphere(int, float)`
  改为读取本模组的球面纬度（`WorldShape#latitudeAt`），使日月/星体高度角、极昼极夜与
  南北半球季节严格跟随球形地图。
- 新增客户端配置 `tfcLatitudeSky`（默认 `true`）：安装 TFC 时由 TFC 的纬度太阳模型
  驱动日月位置，并关闭本模组额外的 Z 轴倾斜，避免重复偏移。
- `/sphere compat` 新增联动模组状态与 TFC 太阳纬度运行时自检：
  `TFC solar latitude adaptation self-check: ... expected=45.00° actual=45.00° (OK)`。
- `ModCompat` 新增联动模组 `m4cne`（AIGC's Manager For Chunks And Entities），
  `/sphere planet` / `/sphere compat` 与首次进服提示会列出它。

### 文档

- README 新增「联动模组」章节，标注
  [AIGC-Manager-For-Chunks-And-Entities](https://github.com/trensjur/AIGC-Manager-For-Chunks-And-Entities)
  及其 API 联动内容；新增 TFC 日月纬度说明与 0.9.9 状态行。
- `docs/0.9.6-天空与环境配置.md` 同步移除缩放项，标注 0.9.9 行为。

## 0.9.8

### 世界生成联动层

- 新增 `ModCompat` 统一检测：TFC、FastNoise（`zfastnoise`）、C2ME、Distant Horizons、
  Ad Astra、Tectonic、Oh The Biomes We've Gone、Epic Terrain；未列出的模组/数据包
  一律安全忽略。
- **TFC 群系气候自动适配**：
  - 新增 `AnnotateClimateMixin`，在 TFC 完成 `AnnotateClimate` 后、`ChooseBiomes` 前
    按星球纬度给 region 温度叠加负偏移；高纬度更容易出现寒冷、冰川、冰盖群系。
  - 新增 `tfcClimateAdaptation`（默认开启）、`tfcAutoLatitudeClimate`（默认开启）、
    `tfcPolarTemperatureDrop`（默认 30°C）。
  - 检测到 TFC 时自动生效，不再要求先打开普通 `latitudeClimate`。
- **FastNoise / C2ME 兼容加固**：
  - 不注入 FastNoise 的 `FastWorldgen`，继续通过原版 `NoiseChunk` 插值器包装坐标变换；
  - 对可能被优化模组改写的注入点使用 `require = 0`，注入失败时安全退化而不是崩溃；
  - 形状保持不可变、生成器状态按实例保存、掩码缓存使用 `ThreadLocal` 并显式清理。

### 星球信息与查询

- 世界生成半径范围由 `64 ~ 64000` 区块扩展为 `80 ~ 256000` 区块。
- 新增 `/sphere planet`：星球半径、地表曲率 `1/R`、Distant Horizons 建议
  `Earth Curve Ratio`、纬度气候与联动状态。
- 新增 `/sphere compat`：已检测模组、TFC 气候状态、`worldgen` 数据包资源数量与命名空间。
- 新增 `showPlanetInfoOnJoin`（默认开启）：玩家首次进入球形世界时在对话栏显示一次
  星球与联动信息，标记保存在玩家持久数据中。

### 客户端 HUD 与天空

- 删除独立经纬度 HUD；改为通过 NeoForge `CustomizeGuiOverlayEvent.DebugText`
  在 F3 的 `XYZ` 行下方插入纬度、经度与海拔。
- 新增客户端配置 `showDebugCoordinates`、`showDecimals`。
- 新增独立日月公转：太阳保持一天一圈，月亮默认 8 个游戏日一圈（`moonOrbitDays`），
  日月不再强制相对 180°；月亮仍在太阳之后绘制，因此月球图层位于太阳之上。
- 新增日食/月食效果（`eclipseEffects`）：新月对齐时在太阳位置叠加暗色本影，
  满月对齐时给月亮叠加暗红色调；可通过 `independentCelestialOrbits` 关闭独立轨道。
- 版本号 0.9.7 → 0.9.8。

## 0.9.7

### 极点移动与穿越

- 新增 `polarWrap`（默认 `true`）：玩家/载具越过极线时不再被卡住或推回，而是
  关于极线反射、经度翻转 180° 环绕到对侧；保留动量、重置摔落距离，并旋转
  yaw 180°，保证继续前进的方向不变。
- `polarPushback` 改为旧版兼容选项（默认 `false`），仅在 `polarWrap = false` 时生效。
- 新增接缝/极点穿越预加载（`preloadEnabled`、`preloadDistance`、`preloadRadiusChunks`）：
  玩家靠近边界时提前在包裹目标处添加区块票据，显著减少传送后等待地形加载。

### 跨边界连续大陆

- `seamContinents` / `polarContinents`（世界生成控制器中的“允许大陆跨边界/极地生成”）
  现在会关闭对应的海洋缓冲带，并在接缝/极线附近对密度与气候做平滑混合：
  - 地形密度在接缝两侧使用镜像采样并加权混合，跨边界不再被切断；
  - 群系气候参数使用同一套混合，跨边界不再突然换群系；
  - 接缝外的镜像带继续生成地形，避免玩家在边界内看到地图外突然变成海洋。
- 新配置 `boundaryBlendWidth`（默认 192 格）控制混合宽度。
- 结构仍然保留 `structureMargin` 安全距离，避免生成半个结构。

### 纬度气候与投影拉伸

- 新增 `latitudeClimate`（默认关闭）与 `latitudeClimateStrength`：
  温度随纬度降低，高纬度更容易生成寒冷/冰族群系。
- 新增 `projectionScale`（默认开启）与 `projectionScaleStrength`：
  按 Equal Earth 投影的经纬向局部比例缩放噪声采样坐标，高纬度东西向特征压缩、
  南北向特征拉伸，使地形在物理空间中的比例接近赤道。
- 投影比例查找表在 `EqualEarthProjection` 构造时预生成，热路径无三角函数。
- 兼容性：以上选项都写入存档形状；旧存档缺少字段时一律保持关闭，避免已生成区块错位。

### 实现细节

- 新增 `SphericalDensity`（密度坐标变换/镜像混合）、`SphericalClimate`（群系气候适配）、
  `CrossingPreloader`（区块票据预加载）。
- 新增 `NoiseInterpolatorMixin`：把坐标变换安装在原版 3D 插值器内部，
  保留插值快速路径，避免根密度函数包装导致逐方块计算。
- `SphericalContext` 改为栈式 ThreadLocal，支持嵌套的列高度/基础高度查询。
- 版本号 0.9.6 → 0.9.7。

## 0.9.6

### 天空与环境视觉效果

- 新增客户端配置：`skyTiltEnabled`、`skyTiltAuto`、`skyTiltStrength`、`skyManualTilt`、
  `sunTextureScale`、`moonTextureScale`、`celestialTextureScale`、`adAstraCompatibility`。
- 原版天空 Mixin（`LevelRendererMixin`）：
  - 太阳 / 月亮四边形支持独立缩放；
  - 日月轨道可附加倾斜角，自动模式按玩家纬度变化；非球形维度退化为
    `z / 30000 * 90°`。
- 可选 Ad Astra 天空兼容（`e2generator.adastra.mixins.json` + `AdAstraMixinPlugin`）：
  对 `ModSkyRenderer` 的天体贴图按路径应用太阳 / 月亮 / 其它天体缩放，并叠加倾斜。
- 新增本地预设库（8 个槽位，`config/e2generator-sky-presets.json`），
  配置页底部新增“打开本地预设库”与“重置天空设置”按钮。
- 新增内置资源包 `gameassets`，首次启动默认启用，可在“资源包”界面关闭：
  - `assets/minecraft/textures/environment/sun.png`；
  - `assets/minecraft/textures/environment/moon_phases.png`（由 `moon.png` 生成）；
  - `assets/ad_astra/textures/environment/*.png`；
  - `assets/adastraextra/textures/sky/*.png`；
  - `assets/stellarview/textures/environment/...`（附加兼容）。
  - 贴图改编自 **Ad Astra 3D**（Yellowcake_3D，MIT），见 `NOTICE.md` 与
    `gameassets/LICENSE.txt`。
- 版本号 0.9.5 → 0.9.6。

## 0.9.5

- 许可证由 All Rights Reserved 改为 **MIT**，新增 `LICENSE` 与 `NOTICE.md`。
- 在 README、模组元数据（`credits`）中注明本模组受 **TFC Eratosthenes** 启发，并按该项目
  **GPL-3.0-or-later** 的要求注明作者（Trygve55）与源码链接。
- 删除 `fromgithub/docs/TFC-Eratosthenes-模组解析.md`。
- 在 README 与 `NOTICE.md` 中增加 **DeepSeek AI** 生成声明、AIGC 内容免责声明与使用注意事项。

### 地理信息查询 API

- 新增公开数据类型：
  - `PlanetGeography`：半径、赤道周长、半子午线、本初子午线、反子午线、赤道、极线、
    地图范围、球面面积/地图面积、大圆距离与经纬度换算。
  - `MapBounds`：地图包围盒（`minX` / `maxX` / `minZ` / `maxZ`）。
  - `GeographicPosition`：方块坐标对应的纬度、经度、是否在地图内、陆地掩码。
- `SphericalWorldApi` 新增查询入口：
  `getPlanetGeography`、`getPrimeMeridianX`、`getAntimeridianX`、`getAntimeridianXAt`、
  `getMeridianLengthOnMap`、`getMeridianArcLength`、`getEquatorLength`、`getEquatorZ`、
  `getEquatorWidth`、`getNorthPoleZ`、`getSouthPoleZ`、`getMapBounds`、
  `getPlanetSurfaceArea`、`getMapArea`、`getLatitude`、`getLongitude`、
  `getZForLatitude`、`getXForLongitude`、`getGeographicPosition`、`isInsideMap`、
  `getLandMask`、`getSurfaceDistance`。
- `PlanetRadiusProvider` 新增默认方法 `planetGeography()`，
  `NoiseBasedChunkGenerator` Mixin 已实现。
- 新命令：`/sphere geography`（别名 `/sphere geo`）。
- 版本号 0.9.4 → 0.9.5。

## 0.9.4

Phase 4–6 全部实现。

### Phase 4 — TFC 兼容（可选）

- 新增 `e2generator.tfc.mixins.json`，由 `TfcMixinPlugin` 在未安装 TFC 时自动跳过。
- `RegionGeneratorMixin`：用世界形状掩码替换 `RegionGenerator#continentFactor`。
- `RegionPointMixin`：在地图外取消 `setLand` / `setIsland` / `setMountain` /
  `setCoastalMountain` / `setVolcanic` / `setBarrierIsland`。
- 新增 `TfcShapeBridge`（不引用 TFC 类型）与 `TfcWorldgenAdapter`（按类名识别 TFC 生成器）。
- `ChunkGeneratorMixin` 对 TFC 生成器同样执行结构/特征过滤。
- 新配置：`tfcCompatibility`、`tfcGridBlockSize`。

### Phase 5 — 优化模组兼容与性能

- 每区块 16×16 掩码缓存（`SphericalContext.beginChunk/endChunk`），密度包装器查表，
  使用 `ThreadLocal` 并在填充结束时显式清理。
- 新配置：`chunkMaskCache`、`densityMask`（c2me 冲突时的退化开关）。
- 新增 `OptimizationCompat`：检测 c2me / Distant Horizons，输出兼容模式与推荐的
  “Earth Curve Ratio”（`160 × 20000 / H`，可配置参考值）。
- `SphericalWorldApi` 新增 `getPlanetCircumference` 与
  `getRecommendedDistantHorizonsCurveRatio`。

### Phase 6 — 数据包预设、API/事件、文档

- 新增 `ShapePreset` 与 `ShapePresetManager`：支持内置预设与
  `data/<namespace>/e2generator/shape/<path>.json`。
- 内置预设：`e2generator:earth`、`half_world`、`compact`、`large`、`rectangle`。
- 新配置：`shapePreset`；`WorldShapeData` 按“待应用预设 → 控制器参数 → 配置预设 → 单独配置”解析。
- 新命令：`/sphere preset list`、`/sphere preset info <id>`。
- 新增公开事件：`WorldShapeCreatedEvent`、`WorldShapeAttachedEvent`、
  `SeamWrapEvent`、`PolarPushbackEvent`。
- 新增 `WorldgenAdapter` SPI 与 `WorldgenAdapters` 注册表。
- 更新 README、实施状态与文档；版本号 0.9.3 → 0.9.4。
