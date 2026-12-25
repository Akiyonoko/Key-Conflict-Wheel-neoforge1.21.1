# 平台差异说明

这个模组有两条产品线，底层按键接管各写各的，界面层目前是两套实现。
**动任何东西之前先看这份**，判断要不要两边都改——不然改了一边、另一边静默落后。

## 两条线

| | NeoForge 线 | Forge 线 |
|---|---|---|
| 工程 | `Key-Conflict-Wheel` | `mod-forge-1.20.1` |
| MC / 加载器 | 1.21.1 / NeoForge 21.1.244 | 1.20.1 / Forge 47.4.28 |
| 构建 | ModDevGradle 2.0.143 | 同左 |
| JDK | 21 | 17 |
| CurseForge 显示名 | `Key Conflict Wheel <ver> [NeoForge 1.21.1]` | `Key Conflict Wheel <ver> [Forge 1.20.1]` |
| 有修饰键 / 组合键 | 有 | **没有**（1.20.1 的 KeyBinding 没这个字段） |
| 界面层状态 | 独立渲染层 + 新动效（WheelRenderer / WheelFx / WheelLayout / WheelTheme / WheelButton） | **尚未移植**，仍是旧的单类自绘界面 |

## 两边一致的文件（改一边就得抄另一边）

- `WheelConfig.java` —— 配置文件读写（只差 `FMLPaths` 的 import 包名）
- `WheelSounds.java` —— 音效
- `KeyRef.java` —— 物理键引用
- `EarlyKeyboardGuard.java` —— GLFW 回调替换，纯 LWJGL，和加载器无关

## 仅 NeoForge 线（重做后的界面层；Forge 线未移植）

- `ConflictWheelScreen.java` —— 状态与交互；几何交给 `WheelLayout`，绘制交给 `WheelRenderer`
- `WheelRenderer.java` —— 轮盘的绘制与动效视觉
- `WheelFx.java` —— 纯显示的动画权重（不参与命中与结算）
- `WheelTheme.java` / `WheelStyle.java` —— 语义色板；存档风格 id 仍是 `vanilla` / `glass`
- `WheelDraw.java` —— 批量绘制原语（渐变、圆角、软阴影、圆头线）
- `MasterMenuScreen.java` / `WheelButton.java` —— 总控菜单面板与按钮样式

往 Forge 线移植界面时，先按 Forge 1.20.1 的 `BufferBuilder` / `mouseScrolled` 签名分别改写，不要直接整文件覆盖。

## 平台独有的

**只有 NeoForge 线有**：

- `KeyMods.java` —— Alt/Ctrl/Shift 与 `KeyModifier` 的换算。Forge 线上不存在这个类，也不应该有。

**两边都有、实现不同**：

| 文件 | NeoForge 1.21.1 | Forge 1.20.1 |
|---|---|---|
| `KeySynth.java` | `fireEvent` 直接调 `mc.keyboardHandler.keyPress(...)`，NeoForge 把它 patch 成了 public | **反射**调同一个方法：先按名字试，失败再按签名 `void(long,int,int,int,int)` 遍历 |
| `ConflictWheelClient.java` | 用 `KeyModifier` 按修饰键分组，`pressMods` 记住每组的归属 | 没有修饰键概念，不分组 |
| `KeyMappingScanner.java` | 注册表只有一个 `ALL` 能被命中 | `ALL` 和 `MAP` **都是** `Map<..., KeyMapping>`，必须优先按字段名 `ALL` 取，否则同键多绑定会被压成一条 |

## 动手前问自己两句

1. **改的是轮盘本身，还是按键接管？**
   - 轮盘本身 → 两边文件字面一致，改完抄过去
   - 按键接管 → 两边都要改，但**分别写**，别直接复制（实现不同）

2. **涉及修饰键吗？**
   - 涉及 → 只有 NeoForge 线能做，Forge 线跳过，并在 changelog 里注明

## 构建

```bash
# NeoForge 线（JDK 21）
gradle build

# Forge 线（JDK 17）
./gradlew.bat build
```

产物在 `build/libs/`。**上传 CurseForge 前先把 jar 复制成显示名格式**，CF 拿文件名当显示名。

## 踩过的坑

- **1.20.1 Forge 运行时用 SRG 名**：`getDeclaredMethod("keyPress")` 找不到（字节码里叫 `m_xxxxx_`），必须按签名兜底；`getDeclaredField("clickCount")` 同理，靠类型扫描。编译能过、运行时静默失效，是最难查的一类。
- **1.21.1 的 `InputEvent.Key` 发得晚**：原版先给 KeyMapping 记了按下，之后才发事件。所以 `EarlyKeyboardGuard` 必须抢在 GLFW 回调层，只监听事件拦不住。
- **`ConflictWheelScreen` 不走 `Minecraft.screen`**：它是覆盖层自绘，别在里面调 `setScreen` / `releaseAll`，否则一开轮盘人就动不了。
- **同上，`KeyMapping.releaseAll()` 之类要避开**：那会清掉所有按键的按下状态。
