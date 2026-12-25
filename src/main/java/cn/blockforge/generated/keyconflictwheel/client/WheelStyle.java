package cn.blockforge.generated.keyconflictwheel.client;

/**
 * 两套界面风格，共用同一套几何、排版与交互，只是主题色板不同。
 * <ul>
 *   <li>{@link #FROSTED} 毛玻璃（默认）：轮盘圆形范围内真实模糊背景，其余透明不挡视野，冷青＝短按、琥珀＝长按；</li>
 *   <li>{@link #GLASS} 暗色玻璃仪表盘：深色半透明玻璃底，冷青＝短按、琥珀＝长按。</li>
 * </ul>
 * 存档里仍按 {@link #id} 字符串保存（毛玻璃沿用 {@code "vanilla"} 这个旧 id，老配置不用改），
 * 认不出来的值回落到 FROSTED。
 */
public enum WheelStyle {
    FROSTED("vanilla", WheelTheme.FROSTED),
    GLASS("glass", WheelTheme.GLASS);

    public final String id;
    private final WheelTheme theme;

    WheelStyle(String id, WheelTheme theme) {
        this.id = id;
        this.theme = theme;
    }

    WheelTheme theme() {
        return theme;
    }

    /** 存档里的字符串 -> 枚举；认不出来的（手改坏了、删掉的风格）一律回到默认的 FROSTED */
    public static WheelStyle byId(String id) {
        if (id != null) {
            for (WheelStyle s : values()) {
                if (s.id.equalsIgnoreCase(id)) return s;
            }
        }
        return FROSTED;
    }

    public WheelStyle next() {
        WheelStyle[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    /** 语言键后缀，和 lang 里的 key_conflict_wheel.style.* 对应 */
    public String langKey() {
        return "key_conflict_wheel.style." + id;
    }
}
