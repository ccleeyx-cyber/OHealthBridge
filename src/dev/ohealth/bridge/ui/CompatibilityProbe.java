package dev.ohealth.bridge.ui;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;

import dev.ohealth.bridge.Config;
import dev.ohealth.bridge.util.SuShell;

/** Lightweight, read-only preflight checks shown before enabling hooks. */
public final class CompatibilityProbe {
    private static final String HEALTH_PKG = "com.heytap.health";
    private static final String CFG = Config.CFG_FILE;

    private CompatibilityProbe() {
    }

    public static String run(Context context) {
        StringBuilder out = new StringBuilder();
        out.append("OHealthBridge 兼容性预检\n");
        out.append("Android: ").append(Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(HEALTH_PKG, 0);
            long versionCode = Build.VERSION.SDK_INT >= 28
                    ? info.getLongVersionCode() : info.versionCode;
            out.append("OPPO 健康: ").append(info.versionName)
                    .append(" (code ").append(versionCode).append(")\n");
        } catch (Throwable t) {
            out.append("OPPO 健康: 未安装或无法读取\n");
        }

        SuShell.Result root = SuShell.exec("id", 5L);
        out.append("Root: ").append(root.success ? "可用" : "不可用").append('\n');
        SuShell.Result cfg = SuShell.exec("if [ -r '" + CFG + "' ]; then echo present; else echo missing; fi", 5L);
        out.append("目标侧配置: ").append(cfg.success && cfg.output.contains("present")
                ? "已写入" : "未写入或不可读").append('\n');

        SuShell.Result scope = SuShell.exec(
                "if grep -ahoE 'dev\\.ohealth\\.bridge|com\\.heytap\\.health' "
                        + "/data/adb/lspd/config/modules_config.db "
                        + "/data/adb/lspd/config/modules_config.db-wal 2>/dev/null | "
                        + "grep -q 'com.heytap.health'; then echo possible; else echo unknown; fi", 5L);
        out.append("LSPosed 作用域: ").append(scope.success && scope.output.contains("possible")
                ? "检测到记录（请确认模块已启用）" : "未确认").append('\n');
        out.append("配置状态: ").append(cfg.success && cfg.output.contains("present")
                ? "可读取，重启健康后生效" : "请先保存配置").append('\n');
        out.append("提示: 预检只能确认基础条件，Hook 是否匹配仍取决于 ROM、健康版本和手表固件。\n");
        return out.toString();
    }
}
