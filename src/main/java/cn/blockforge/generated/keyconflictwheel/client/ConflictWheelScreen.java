package cn.blockforge.generated.keyconflictwheel.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 冲突快捷键轮盘：状态、输入与生命周期。
 *
 * <p>代码分区（按方法名找）：
 * <ul>
 *   <li>{@code layout()} —— 交给 {@link WheelLayout} 算几何；渲染、命中、结算共用同一份结果</li>
 *   <li>{@code sampleMouse() / updateZone() / mouse*()} —— 全部交互：选扇区、拖位置、缩放、重排、拖按钮排</li>
 *   <li>{@code enterAdjust() / confirmAdjust() / cancelAdjust()} —— 调整模式的进出与回滚</li>
 *   <li>{@code fireOnRelease()} —— 松开物理键那一刻的结算：内圈短按、外圈长按、中心取消</li>
 *   <li>{@code intent()} —— 底部“现在松开会怎样”的文案</li>
 * </ul>
 * 所有绘制与动画在 {@link WheelRenderer} / {@link WheelFx} 里；它们只读这里的状态，不反过来改。
 *
 * <p>本类走覆盖层自绘，不交给 {@code Minecraft.screen}：别在这里调用依赖“界面已打开”的原版逻辑
 * （比如 {@code setScreen / releaseAll}），否则一开轮盘人就动不了。
 */
public final class ConflictWheelScreen extends Screen {

    /** 区域编码：-2 圆外、-1 中心孔、0 缓冲/按钮区、1 内圈(短按)、2 外圈(长按) */
    static final int ZONE_OUTSIDE = -2;
    static final int ZONE_CENTER = -1;
    static final int ZONE_BUFFER = 0;
    static final int ZONE_SHORT = 1;
    static final int ZONE_LONG = 2;

    final KeyRef ref;
    /** 这次轮盘开在哪个修饰键组上（NONE＝普通单键）；扇区标签据此加 Alt+/Ctrl+ 前缀 */
    final KeyModifier mods;
    final List<KeyMapping> bindings;
    int count;

    final WheelLayout geo = new WheelLayout();
    final WheelFx fx = new WheelFx();
    /** 操作说明卡片的 × 这一帧的命中圆（仅显示层算几何，输入层只读它；<=0 表示当前没有） */
    float helpCloseX, helpCloseY, helpCloseR;
    /** 说明被关掉后左上角 ? 小按钮的命中圆 */
    float helpOpenX, helpOpenY, helpOpenR;

    int zone = ZONE_OUTSIDE;
    int sector = -1;
    boolean firstSample = true;
    boolean finished;
    /** 覆盖层模式：不交给 Minecraft.screen，游戏照常运行，只在本类里自绘 */
    boolean overlay;
    double lastMouseX = -9999, lastMouseY = -9999;

    // ---------- 调整位置模式 ----------
    boolean adjustMode;
    boolean dragging;
    boolean positionSettled;        // 本次调整已保存/已还原，退出时不用再回滚
    double grabDX, grabDY;          // 按下点相对轮盘中心，拖动时保持这个把手位置
    double entryOffsetX, entryOffsetY; // 进入调整模式时的位置，取消时还原
    int hotCross = -1;              // 当前鼠标悬停在哪个 × 上
    int hoverSector = -1;           // 调整模式下鼠标悬停在哪个扇区上（弹提示框用）
    boolean adjustFirstSample;      // 进入调整模式后的第一帧采样不播悬停音
    double entryScale;              // 进入调整模式时的大小（取消时还原）
    List<String> entryOrder = List.of(); // 进入调整模式时的扇区顺序（取消时还原）

    // ---------- 轮盘右下角的两个小把手（仅调整模式） ----------
    int hotHandle = -1;             // 悬停在哪个把手上：1=移动 2=缩放
    boolean scaling;                // 正按住缩放把手
    double scaleStartY, scaleStartValue;

    // ---------- 拖扇区改顺序（仅调整模式） ----------
    int reorderFrom = -1;           // 正被"拿起来"的那个扇区（当前索引）

    // ---------- 右下角那排小按钮：右键按住可整排挪位置 ----------
    boolean hudDragging;
    double hudGrabDX, hudGrabDY;    // 按下点相对主按钮中心

    public ConflictWheelScreen(KeyRef ref, List<KeyMapping> bindings, KeyModifier mods) {
        super(Component.translatable("key_conflict_wheel.wheel.title"));
        this.ref = ref;
        this.mods = mods == null ? KeyModifier.NONE : mods;
        this.bindings = new ArrayList<>(bindings);
        this.count = this.bindings.size();
        this.fx.restart();
    }

    public KeyRef getRef() {
        return ref;
    }

    /** 松开物理键时是否要忽略（调整位置模式下轮盘被"临时锁定"） */
    public boolean isAdjusting() {
        return adjustMode;
    }

    // ---------- 覆盖层模式 ----------

    /**
     * 以覆盖层方式打开：仍按一个界面初始化自己，但不交给 Minecraft.screen。
     * 这样原版不会调用 KeyMapping.releaseAll()，世界与键盘照常运转，轮盘只是画在最上层。
     */
    public void openAsOverlay(Minecraft mc, int guiWidth, int guiHeight) {
        this.overlay = true;
        this.init(mc, guiWidth, guiHeight);
        this.layout();
        this.fx.restart();
    }

    /** 已经结算／被取消，可以关掉了 */
    public boolean isFinished() {
        return finished;
    }

    /** 外部（ESC）要求关闭：调整模式下等于取消调整，否则直接取消轮盘 */
    public void requestClose() {
        if (finished) return;
        if (adjustMode) {
            cancelAdjust();
        } else {
            closeWheel();
        }
    }

    /** 只有非覆盖层模式才需要把 this 从 Minecraft.screen 上摘下来 */
    private void closeScreenRef() {
        if (!overlay && this.minecraft != null) this.minecraft.setScreen(null);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        super.removed();
        // 正用右键挪那排小按钮时界面被关掉了：把挪到的位置存下来，别半途而废
        if (hudDragging) {
            hudDragging = false;
            WheelConfig.get().saveButtons();
        }
        // 调整中途被别的原因关掉（退出世界等）：位置／大小／顺序还原，别留下半截改动
        if (adjustMode && !positionSettled) restoreEntryState();
        // 没结算就被关掉（ESC 等）：这个键还按着的话，要等它真正抬起才允许再弹轮盘
        if (!finished && !adjustMode && ConflictWheelClient.isPhysicallyDown(ref)) {
            ConflictWheelClient.INSTANCE.lockUntilRelease(ref);
        }
    }

    // ---------- 渲染入口 ----------

    // 供同包的渲染器读取原版 Screen 的受保护字段
    net.minecraft.client.gui.Font uiFont() {
        return this.font;
    }

    Component uiTitle() {
        return this.title;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        if (overlay && this.minecraft != null) {
            // 覆盖层没有原版 setScreen 帮忙初始化尺寸，窗口一改大小就得自己跟上
            this.width = this.minecraft.getWindow().getGuiScaledWidth();
            this.height = this.minecraft.getWindow().getGuiScaledHeight();
        }
        layout();
        sampleMouse(mouseX, mouseY);
        if (count <= 0) return;
        fx.frame();
        WheelRenderer.render(graphics, this);
    }

    private void layout() {
        geo.update(this.width, this.height, WheelConfig.get());
    }

    private void sampleMouse(double mx, double my) {
        this.lastMouseX = mx;
        this.lastMouseY = my;
        if (adjustMode) {
            // 拖动中（挪轮盘／缩放／拿扇区／挪按钮）不点亮 ×／把手、也不弹扇区提示，免得挡视线
            boolean busy = dragging || scaling || reorderFrom >= 0 || hudDragging;
            int c = busy ? -1 : crossAt(mx, my);
            int h = busy ? -1 : handleAt(mx, my);
            boolean crossChanged = c != hotCross;
            boolean handleChanged = h != hotHandle;
            hotCross = c;
            hotHandle = h;
            int hs = (busy || c >= 0 || h >= 0) ? -1 : sectorUnderMouse(mx, my);
            boolean sectorChanged = hs != hoverSector;
            hoverSector = hs;
            if (adjustFirstSample) {
                adjustFirstSample = false;
            } else if ((crossChanged && c >= 0) || (handleChanged && h >= 0) || (sectorChanged && hs >= 0)) {
                WheelSounds.hover();
            }
            zone = ZONE_BUFFER;
            sector = -1;
            return;
        }
        hotCross = -1;
        hotHandle = -1;
        hoverSector = -1;
        updateZone(mx, my);
    }

    /** 调整模式下：鼠标压在哪个扇区上（内圈／分界环／外圈都算；中心孔、圆外、按钮、把手上不算，返回 -1） */
    private int sectorUnderMouse(double mx, double my) {
        if (count <= 0) return -1;
        if (inConfirmButton(mx, my) || inCenterButton(mx, my) || inCancelButton(mx, my)) return -1;
        if (inMoveHandle(mx, my) || inScaleHandle(mx, my) || inHudGroup(mx, my)) return -1;
        double dx = mx - geo.cx;
        double dy = my - geo.cy;
        double dist = Math.sqrt(dx * dx + dy * dy);
        if (dist < geo.rHole || dist > geo.rOuter) return -1;
        return sectorIndexByAngle(dx, dy);
    }

    /** 相对轮盘中心的方向落在第几个扇区（-1 = 算不出） */
    private int sectorIndexByAngle(double dx, double dy) {
        if (count <= 0) return -1;
        double ang = Math.atan2(dy, dx) + Math.PI / 2.0;
        double rel = ((ang % (Math.PI * 2)) + Math.PI * 2) % (Math.PI * 2);
        int s = (int) (rel / (Math.PI * 2) * count);
        return Math.max(0, Math.min(count - 1, s));
    }

    /** 拖扇区改顺序时认目标扇区：只要不在中心孔里，圆外也按方向认，拖着更跟手 */
    private int sectorByAngle(double mx, double my) {
        double dx = mx - geo.cx;
        double dy = my - geo.cy;
        if (dx * dx + dy * dy < (geo.rHole * 0.6) * (geo.rHole * 0.6)) return -1;
        return sectorIndexByAngle(dx, dy);
    }

    /** 这个扇区此刻是否"发亮"：正常模式＝鼠标选中的，调整模式＝鼠标悬停的或被拿起来的 */
    boolean isHot(int i) {
        if (adjustMode) return i == hoverSector || i == reorderFrom;
        return i == sector && (zone == ZONE_SHORT || zone == ZONE_LONG);
    }

    /** 依据鼠标坐标更新当前所在圈层/扇区（渲染和松开结算都调用这里） */
    private void updateZone(double mx, double my) {
        double dx = mx - geo.cx;
        double dy = my - geo.cy;
        double dist = Math.sqrt(dx * dx + dy * dy);

        int newZone;
        int newSector = -1;
        if (inBlacklistButton(mx, my) || inStopButton(mx, my) || inAdjustButton(mx, my)
                || inStyleButton(mx, my)) {
            newZone = ZONE_BUFFER;
        } else if (dist <= geo.rHole) {
            newZone = ZONE_CENTER;
        } else if (dist < geo.rSplitA) {
            newZone = ZONE_SHORT;
        } else if (dist <= geo.rSplitB) {
            newZone = ZONE_BUFFER;
        } else if (dist <= geo.rOuter) {
            newZone = ZONE_LONG;
        } else {
            newZone = ZONE_OUTSIDE;
        }
        if (newZone == ZONE_SHORT || newZone == ZONE_LONG) {
            double ang = Math.atan2(dy, dx) + Math.PI / 2.0;
            double rel = ((ang % (Math.PI * 2)) + Math.PI * 2) % (Math.PI * 2);
            newSector = (int) (rel / (Math.PI * 2) * count);
            if (newSector >= count) newSector = count - 1;
            if (newSector < 0) newSector = 0;
        }

        boolean changed = newZone != zone || newSector != sector;
        if (changed) {
            zone = newZone;
            sector = newSector;
            if (!firstSample && (zone == ZONE_SHORT || zone == ZONE_LONG)) {
                WheelSounds.hover();
            }
        }
        firstSample = false;
    }

    /**
     * 玩家松开物理键时由 ConflictWheelClient 调用：
     * 以此刻鼠标所在圈层结算——内圈短按、外圈长按开关、中心孔取消或收摊。
     * 调整位置模式下轮盘被临时锁定，不做任何结算。
     */
    public void fireOnRelease() {
        if (finished || adjustMode) return;
        layout();
        updateZone(lastMouseX, lastMouseY);
        if (sector >= 0 && (zone == ZONE_SHORT || zone == ZONE_LONG)) {
            fire(zone, sector);
        } else {
            finished = true;
            // 中心孔：该键上有长按在跑就把它们结束掉；其余地方松开＝纯取消
            if (zone == ZONE_CENTER) ConflictWheelClient.INSTANCE.stopHoldsOn(ref);
            closeScreenRef();
        }
    }

    private void fire(int zone, int sector) {
        if (finished) return;
        finished = true;
        KeyMapping target = bindings.get(sector);
        ConflictWheelClient client = ConflictWheelClient.INSTANCE;
        closeScreenRef();
        if (zone == ZONE_SHORT) {
            client.triggerShortPress(ref, target);
        } else {
            client.toggleLongHold(ref, target);
        }
        WheelSounds.confirm();
    }

    // ---------- 鼠标 ----------

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (finished) return true;
        layout();

        // 操作说明卡片的关闭 × / 关掉后的 ? 重新打开按钮（仅正常模式、鼠标左键）
        if (!adjustMode && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            WheelConfig hcfg = WheelConfig.get();
            if (helpCloseR > 0f && isOverHelp(mx, my, helpCloseX, helpCloseY, helpCloseR)) {
                hcfg.helpHidden = true;
                hcfg.save();
                WheelSounds.openMenu();
                return true;
            }
            if (hcfg.helpHidden && helpOpenR > 0f && isOverHelp(mx, my, helpOpenX, helpOpenY, helpOpenR)) {
                hcfg.helpHidden = false;
                hcfg.save();
                WheelSounds.openMenu();
                return true;
            }
        }

        // 右键按在右下角那排小按钮上＝把它们拖走（不算"取消／关闭轮盘"）
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && inHudGroup(mx, my)) {
            hudDragging = true;
            hudGrabDX = mx - geo.bxc;
            hudGrabDY = my - geo.byc;
            WheelSounds.hover();
            return true;
        }

        if (adjustMode) {
            if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
                cancelAdjust();
                return true;
            }
            if (button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
                if (inConfirmButton(mx, my)) {
                    confirmAdjust();
                    return true;
                }
                if (inCancelButton(mx, my)) {
                    cancelAdjust();
                    return true;
                }
                if (inCenterButton(mx, my)) {
                    snapToCenter();
                    return true;
                }
                int c = crossAt(mx, my);
                if (c >= 0) {
                    unbindSector(c);
                    return true;
                }
                if (inMoveHandle(mx, my)) {
                    // 移动把手：整块轮盘跟着手走
                    dragging = true;
                    grabDX = mx - geo.cx;
                    grabDY = my - geo.cy;
                    return true;
                }
                if (inScaleHandle(mx, my)) {
                    // 缩放把手：按住上下拖，向上＝放大
                    scaling = true;
                    scaleStartY = my;
                    scaleStartValue = WheelConfig.get().wheelScale;
                    return true;
                }
                int s = sectorUnderMouse(mx, my);
                if (s >= 0) {
                    // 按住某个功能＝把它"拿起来"，拖到别的扇区就换顺序
                    reorderFrom = s;
                    return true;
                }
                // 其余地方（中心孔、圆外）：抓住轮盘开始拖动
                dragging = true;
                grabDX = mx - geo.cx;
                grabDY = my - geo.cy;
                return true;
            }
            return true;
        }

        if (button == 0 && inBlacklistButton(mx, my)) {
            finished = true;
            WheelConfig.get().blacklist(ref);
            ConflictWheelClient.INSTANCE.clearHold(ref);
            WheelSounds.blacklist();
            tell("key_conflict_wheel.msg.blacklisted", ref.display());
            closeScreenRef();
            return true;
        }
        if (button == 0 && inStyleButton(mx, my)) {
            WheelStyle next = WheelConfig.get().cycleStyle();
            WheelSounds.openMenu();
            tell("key_conflict_wheel.style.switched", Component.translatable(next.langKey()));
            return true;
        }
        if (button == 0 && inAdjustButton(mx, my)) {
            enterAdjust();
            return true;
        }
        if (button == 0 && inStopButton(mx, my)) {
            finished = true;
            ConflictWheelClient.INSTANCE.stopHoldsOn(ref);
            closeScreenRef();
            return true;
        }
        if (button == 1) {
            finished = true;
            closeScreenRef();
            return true;
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dragX, double dragY) {
        // 挪那排小按钮
        if (hudDragging && button == GLFW.GLFW_MOUSE_BUTTON_RIGHT) {
            WheelConfig cfg = WheelConfig.get();
            layout();
            // 记成相对默认位置的屏幕比例：换全屏/小窗口时整排按钮按比例跟着缩放走
            double targetX = mx - hudGrabDX;
            double targetY = my - hudGrabDY;
            cfg.moveButtonsTo((targetX - WheelLayout.hudDefaultX(this.width, geo.bs)) / Math.max(1, this.width),
                    (targetY - WheelLayout.hudDefaultY(this.height, geo.bs)) / Math.max(1, this.height));
            layout();
            return true;
        }

        if (!adjustMode || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return super.mouseDragged(mx, my, button, dragX, dragY);
        }

        if (scaling) {
            double dy = scaleStartY - my;                       // 往上拖＝变大
            WheelConfig.get().scaleWheelTo(scaleStartValue + dy * 0.0042);
            layout();
            return true;
        }

        if (reorderFrom >= 0) {
            int to = sectorByAngle(mx, my);
            if (to >= 0 && to < count && to != reorderFrom) {
                KeyMapping moved = bindings.remove(reorderFrom);
                bindings.add(to, moved);
                reorderFrom = to;
                hoverSector = -1;
                hotCross = -1;
                WheelSounds.hover();
            }
            return true;
        }

        if (dragging) {
            WheelConfig cfg = WheelConfig.get();
            double nx = mx - grabDX - WheelLayout.baseCx(this.width);
            double ny = my - grabDY - WheelLayout.baseCy(this.height);
            // 靠近正中时吸附，方便对齐
            if (Math.abs(nx) < 4.0 && Math.abs(ny) < 4.0) {
                nx = 0.0;
                ny = 0.0;
            }
            cfg.moveWheelTo(nx, ny);
            layout();
            // 再把"贴到屏幕边缘后实际显示的位置"回填，并更新抓取点：
            // 这样拖出边界再拖回来不会突然跳一下，保存的也始终是可见位置
            cfg.moveWheelTo(geo.cx - WheelLayout.baseCx(this.width), geo.cy - WheelLayout.baseCy(this.height));
            grabDX = mx - geo.cx;
            grabDY = my - geo.cy;
            return true;
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (button == GLFW.GLFW_MOUSE_BUTTON_RIGHT && hudDragging) {
            hudDragging = false;
            WheelConfig.get().saveButtons();
            WheelSounds.confirm();
            tell("key_conflict_wheel.msg.btn_pos_saved");
            return true;
        }
        if (adjustMode && button == GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            dragging = false;
            if (scaling) {
                scaling = false;
                WheelSounds.confirm();
            }
            if (reorderFrom >= 0) {
                reorderFrom = -1;
                WheelSounds.endHold();
                layout();
            }
        }
        return super.mouseReleased(mx, my, button);
    }

    /** 滚轮滚在缩放把手上：一格 5%，微调更省事 */
    @Override
    public boolean mouseScrolled(double mx, double my, double scrollX, double scrollY) {
        if (adjustMode && !hudDragging && inScaleHandle(mx, my)) {
            WheelConfig cfg = WheelConfig.get();
            cfg.scaleWheelTo(cfg.wheelScale + (scrollY > 0 ? 0.05 : -0.05));
            layout();
            WheelSounds.hover();
            return true;
        }
        return super.mouseScrolled(mx, my, scrollX, scrollY);
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            requestClose();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    // ---------- 调整位置模式 ----------

    private void enterAdjust() {
        adjustMode = true;
        positionSettled = false;
        dragging = false;
        scaling = false;
        reorderFrom = -1;
        hotHandle = -1;
        WheelConfig cfg = WheelConfig.get();
        entryOffsetX = cfg.offsetX;
        entryOffsetY = cfg.offsetY;
        entryScale = cfg.wheelScale;
        entryOrder = new ArrayList<>(bindings.size());
        for (KeyMapping mapping : bindings) entryOrder.add(mapping.getName());
        zone = ZONE_BUFFER;
        sector = -1;
        hoverSector = -1;
        adjustFirstSample = true;
        WheelSounds.open();
    }

    private void confirmAdjust() {
        WheelConfig cfg = WheelConfig.get();
        // 落盘的是"当前真正显示出来的位置"，与屏幕夹取结果一致
        cfg.moveWheelTo(geo.cx - WheelLayout.baseCx(this.width), geo.cy - WheelLayout.baseCy(this.height));
        cfg.rememberOrder(ref, bindings);
        cfg.savePosition();
        positionSettled = true;
        adjustMode = false;
        dragging = false;
        scaling = false;
        reorderFrom = -1;
        WheelSounds.confirm();
        tell("key_conflict_wheel.msg.pos_saved");
        closeWheel();
    }

    private void cancelAdjust() {
        restoreEntryState();
        positionSettled = true;
        adjustMode = false;
        dragging = false;
        scaling = false;
        reorderFrom = -1;
        WheelSounds.blacklist();
        tell("key_conflict_wheel.msg.pos_reverted");
        closeWheel();
    }

    private void snapToCenter() {
        WheelConfig.get().moveWheelTo(0.0, 0.0);
        layout();
        WheelSounds.hover();
    }

    /** 取消／中途被关闭：位置、大小、扇区顺序全部回到进调整模式之前 */
    private void restoreEntryState() {
        WheelConfig cfg = WheelConfig.get();
        cfg.moveWheelTo(entryOffsetX, entryOffsetY);
        cfg.scaleWheelTo(entryScale);
        if (!entryOrder.isEmpty()) {
            Map<String, Integer> rank = new HashMap<>();
            for (int i = 0; i < entryOrder.size(); i++) rank.putIfAbsent(entryOrder.get(i), i);
            bindings.sort(Comparator
                    .comparingInt((KeyMapping m) -> rank.getOrDefault(m.getName(), Integer.MAX_VALUE))
                    .thenComparing(KeyMapping::getName));
            count = bindings.size();
        }
        reorderFrom = -1;
        hoverSector = -1;
        hotCross = -1;
    }

    private void closeWheel() {
        finished = true;
        // 键还按着才需要等它抬起（否则会白白吞掉玩家下一次按键）
        if (ConflictWheelClient.isPhysicallyDown(ref)) {
            ConflictWheelClient.INSTANCE.lockUntilRelease(ref);
        }
        closeScreenRef();
    }

    /** 点扇区外的 ×：取消这个功能的快捷键（真的解绑，会在原版按键设置里显示"未绑定"） */
    private void unbindSector(int index) {
        if (index < 0 || index >= count) return;
        KeyMapping target = bindings.get(index);
        Component name = target.getDisplayName().copy();
        ConflictWheelClient.INSTANCE.unbindBinding(ref, target);
        bindings.remove(index);
        count = bindings.size();
        hotCross = -1;
        sector = -1;
        hoverSector = -1;
        reorderFrom = -1;
        firstSample = true;
        WheelSounds.blacklist();
        if (count == 0) {
            // 这个键上的快捷键全被取消了：轮盘没内容可显示，保存当前位置收摊
            WheelConfig cfg = WheelConfig.get();
            cfg.moveWheelTo(geo.cx - WheelLayout.baseCx(this.width), geo.cy - WheelLayout.baseCy(this.height));
            cfg.rememberOrder(ref, bindings);
            cfg.savePosition();
            adjustMode = false;
            tell("key_conflict_wheel.msg.wheel_empty", ref.display());
            closeWheel();
            return;
        }
        tell("key_conflict_wheel.msg.unbound", name, ref.display());
        if (count == 1) {
            tell("key_conflict_wheel.msg.no_conflict_anymore", ref.display());
        }
    }

    // ---------- 命中判定 ----------

    private static boolean isOverHelp(double mx, double my, float hx, float hy, float hr) {
        float dx = (float) mx - hx;
        float dy = (float) my - hy;
        float rr = hr + 2f;
        return dx * dx + dy * dy <= rr * rr;
    }

    boolean inBlacklistButton(double mx, double my) {
        return !adjustMode && Math.abs(mx - geo.bxc) <= geo.bs && Math.abs(my - geo.byc) <= geo.bs;
    }

    boolean inAdjustButton(double mx, double my) {
        return !adjustMode && Math.abs(mx - geo.axc) <= geo.bs && Math.abs(my - geo.cyc) <= geo.bs;
    }

    boolean inStyleButton(double mx, double my) {
        return !adjustMode && Math.abs(mx - geo.stx) <= geo.bs && Math.abs(my - geo.byc) <= geo.bs;
    }

    boolean inConfirmButton(double mx, double my) {
        return adjustMode && Math.abs(mx - geo.bxc) <= geo.bs && Math.abs(my - geo.byc) <= geo.bs;
    }

    boolean inCancelButton(double mx, double my) {
        return adjustMode && Math.abs(mx - geo.sxc) <= geo.bs && Math.abs(my - geo.syc) <= geo.bs;
    }

    boolean inCenterButton(double mx, double my) {
        return adjustMode && Math.abs(mx - geo.mxc) <= geo.bs && Math.abs(my - geo.cyc) <= geo.bs;
    }

    boolean inStopButton(double mx, double my) {
        return !adjustMode && ConflictWheelClient.holdsOn(ref) > 0
                && Math.abs(mx - geo.sxc) <= geo.bs && Math.abs(my - geo.syc) <= geo.bs;
    }

    // ---------- 轮盘右下角的两个小把手（仅调整模式） ----------

    /** 移动把手：按住拖动整个轮盘 */
    private boolean inMoveHandle(double mx, double my) {
        return adjustMode && Math.abs(mx - geo.mvx) <= geo.hb * 1.15f && Math.abs(my - geo.mvy) <= geo.hb * 1.15f;
    }

    /** 缩放把手：按住上下拖放大缩小（滚轮也认） */
    private boolean inScaleHandle(double mx, double my) {
        return adjustMode && Math.abs(mx - geo.scx) <= geo.hb * 1.15f && Math.abs(my - geo.scy) <= geo.hb * 1.15f;
    }

    /** 悬停命中了哪个把手：1=移动 2=缩放，都没命中 -1（× 优先于把手，免得误触） */
    private int handleAt(double mx, double my) {
        if (!adjustMode || crossAt(mx, my) >= 0) return -1;
        if (inScaleHandle(mx, my)) return 2;
        if (inMoveHandle(mx, my)) return 1;
        return -1;
    }

    /** 右下角那排小按钮（含下面那行小字）的整体范围：右键按住它就能挪位置 */
    private boolean inHudGroup(double mx, double my) {
        double x0 = Math.min(geo.axc, geo.bxc) - geo.bs - 3.0;
        double x1 = Math.max(geo.axc, geo.bxc) + geo.bs + 3.0;
        double y0 = geo.cyc - geo.bs - 3.0;
        double y1 = geo.cyc + geo.bs + this.font.lineHeight + 8.0;
        return mx >= x0 && mx <= x1 && my >= y0 && my <= y1;
    }

    /** 鼠标落在第几个 × 上（没有返回 -1） */
    private int crossAt(double mx, double my) {
        if (!adjustMode || count <= 0) return -1;
        float base = (float) (-Math.PI / 2);
        float step = (float) (Math.PI * 2) / count;
        for (int i = 0; i < count; i++) {
            float mid = base + (i + 0.5f) * step;
            float x = geo.cx + (float) Math.cos(mid) * geo.rCross;
            float y = geo.cy + (float) Math.sin(mid) * geo.rCross;
            if (Math.abs(mx - x) <= geo.crossSize * 1.2f && Math.abs(my - y) <= geo.crossSize * 1.2f) return i;
        }
        return -1;
    }

    float crossX(int i) {
        float mid = (float) (-Math.PI / 2) + (i + 0.5f) * ((float) (Math.PI * 2) / count);
        return geo.cx + (float) Math.cos(mid) * geo.rCross;
    }

    float crossY(int i) {
        float mid = (float) (-Math.PI / 2) + (i + 0.5f) * ((float) (Math.PI * 2) / count);
        return geo.cy + (float) Math.sin(mid) * geo.rCross;
    }

    // ---------- 底部文案 ----------

    /** 现在松开会发生什么 */
    static final class Intent {
        final Component text;
        final int color;

        Intent(Component text, int color) {
            this.text = text;
            this.color = color;
        }
    }

    Intent intent() {
        if (sector >= 0 && (zone == ZONE_SHORT || zone == ZONE_LONG)) {
            KeyMapping m = bindings.get(sector);
            Component name = m.getDisplayName().copy().withStyle(ChatFormatting.WHITE)
                    .append(Component.literal(" · ").withStyle(ChatFormatting.DARK_GRAY))
                    .append(Component.translatable(m.getCategory()).withStyle(ChatFormatting.AQUA));
            if (zone == ZONE_SHORT) {
                return new Intent(Component.translatable("key_conflict_wheel.wheel.release.short", name), 0xFF7FE3A6);
            }
            if (ConflictWheelClient.isHeld(m)) {
                return new Intent(Component.translatable("key_conflict_wheel.wheel.release.long_stop", name), 0xFFFF9B6E);
            }
            return new Intent(Component.translatable("key_conflict_wheel.wheel.release.long", name), 0xFFFFC86B);
        }
        if (zone == ZONE_CENTER && ConflictWheelClient.holdsOn(ref) > 0) {
            return new Intent(Component.translatable("key_conflict_wheel.wheel.release.center_stop",
                    ConflictWheelClient.holdsOn(ref)), 0xFFFF8C9C);
        }
        return new Intent(Component.translatable("key_conflict_wheel.wheel.release.cancel"), 0xFFA9B6C8);
    }

    // ---------- 杂项 ----------

    private void tell(String key, Object... args) {
        ConflictWheelClient.INSTANCE.tell(key, args);
    }
}
