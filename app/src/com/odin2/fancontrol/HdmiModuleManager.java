package com.odin2.fancontrol;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Properties;

public final class HdmiModuleManager {

    public static final String MODULE_ID = "odin2-hdmi-fix";
    public static final String MODULE_DIR = "/data/adb/modules/" + MODULE_ID;
    private static final String ASSET_ZIP = "odin2-hdmi-fix.zip";
    private static final String ASSET_META = "odin2-hdmi-fix.meta";
    private static final String PREFS_NAME = "hdmi_module_prefs";
    private static final String KEY_LAST_SHA256 = "last_installed_sha256";

    public enum State {
        NO_ROOT,
        NOT_INSTALLED,
        DISABLED,
        PENDING_REBOOT,
        ACTIVE
    }

    public static final class ModuleStatus {
        public State state = State.NO_ROOT;
        public String installedVersion = "";
        public int installedVersionCode = 0;
        public int bundledVersionCode = 1;
        public String bundledSha256 = "";
        public boolean ksudAvailable = false;
        public boolean mounted = false;
    }

    public static final class InstallResult {
        public boolean success = false;
        public boolean rebootRequired = true;
        public String message = "";
    }

    private HdmiModuleManager() {}

    private static Properties readBundledMeta(Context context) {
        Properties props = new Properties();
        try (InputStream is = context.getAssets().open(ASSET_META)) {
            props.load(is);
        } catch (Exception ignored) {
        }
        return props;
    }

    public static ModuleStatus inspectStatus(Context context) {
        ModuleStatus st = new ModuleStatus();
        Properties meta = readBundledMeta(context);
        try {
            st.bundledVersionCode = Integer.parseInt(meta.getProperty("versionCode", "1").trim());
        } catch (Exception ignored) {
            st.bundledVersionCode = 1;
        }
        st.bundledSha256 = meta.getProperty("sha256", "").trim();

        String uid = FanController.execRoot("id -u");
        if (uid == null || !"0".equals(uid.trim())) {
            st.state = State.NO_ROOT;
            return st;
        }

        String probe = FanController.execRoot(
                "if [ -x /data/adb/ksud ]; then echo ksud=1; else echo ksud=0; fi; " +
                "if [ -d " + MODULE_DIR + " ]; then echo exists=1; else echo exists=0; fi; " +
                "if [ -f " + MODULE_DIR + "/disable ]; then echo disable=1; else echo disable=0; fi; " +
                "if [ -f " + MODULE_DIR + "/remove ]; then echo remove=1; else echo remove=0; fi; " +
                "if [ -f " + MODULE_DIR + "/update ] || [ -d /data/adb/modules_update/" + MODULE_ID + " ]; then echo update=1; else echo update=0; fi; " +
                "if grep -q 'libsdedrm.so' /proc/mounts 2>/dev/null || [ -s " + MODULE_DIR + "/mount.log ]; then echo mounted=1; else echo mounted=0; fi; " +
                "if [ -f " + MODULE_DIR + "/module.prop ]; then cat " + MODULE_DIR + "/module.prop; fi"
        );
        if (probe == null) {
            st.state = State.NO_ROOT;
            return st;
        }

        boolean exists = false;
        boolean disabled = false;
        boolean removed = false;
        boolean pendingUpdate = false;

        for (String line : probe.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            switch (k) {
                case "ksud": st.ksudAvailable = "1".equals(v); break;
                case "exists": exists = "1".equals(v); break;
                case "disable": disabled = "1".equals(v); break;
                case "remove": removed = "1".equals(v); break;
                case "update": pendingUpdate = "1".equals(v); break;
                case "mounted": st.mounted = "1".equals(v); break;
                case "version": st.installedVersion = v; break;
                case "versionCode":
                    try { st.installedVersionCode = Integer.parseInt(v); } catch (Exception ignored) {}
                    break;
            }
        }

        if (!exists && !pendingUpdate) {
            st.state = State.NOT_INSTALLED;
        } else if (disabled || removed) {
            st.state = State.DISABLED;
        } else if (pendingUpdate || !st.mounted) {
            st.state = State.PENDING_REBOOT;
        } else {
            st.state = State.ACTIVE;
        }
        return st;
    }

    public static InstallResult autoInstallIfNeeded(Context context) {
        ModuleStatus st = inspectStatus(context);
        if (st.state == State.NO_ROOT) {
            return null;
        }
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        String lastSha = prefs.getString(KEY_LAST_SHA256, "");

        boolean sameBundledSha = !st.bundledSha256.isEmpty() && st.bundledSha256.equals(lastSha);
        boolean upToDateInstalled = (st.state == State.ACTIVE || st.state == State.PENDING_REBOOT)
                && st.installedVersionCode >= st.bundledVersionCode;

        if (upToDateInstalled || (sameBundledSha && st.state == State.PENDING_REBOOT)) {
            return null;
        }
        return installModule(context);
    }

    public static InstallResult installModule(Context context) {
        InstallResult res = new InstallResult();
        File cacheZip = new File(context.getCacheDir(), ASSET_ZIP);
        try (InputStream is = context.getAssets().open(ASSET_ZIP);
             FileOutputStream fos = new FileOutputStream(cacheZip)) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = is.read(buf)) > 0) {
                fos.write(buf, 0, n);
            }
        } catch (Exception e) {
            res.success = false;
            res.message = "释放内置模块包失败: " + e.getMessage();
            return res;
        }

        String tmpZip = "/data/local/tmp/" + ASSET_ZIP;
        String srcPath = cacheZip.getAbsolutePath().replace("'", "'\\''");
        String cmd =
                "cp '" + srcPath + "' '" + tmpZip + "' && chmod 644 '" + tmpZip + "' && " +
                "if [ -x /data/adb/ksud ]; then " +
                "  /data/adb/ksud module install '" + tmpZip + "'; rc=$?; " +
                "else " +
                "  mkdir -p /data/adb/modules_update/" + MODULE_ID + " && " +
                "  unzip -o '" + tmpZip + "' -d /data/adb/modules_update/" + MODULE_ID + " >/dev/null && " +
                "  chmod 755 /data/adb/modules_update/" + MODULE_ID + "/post-fs-data.sh; rc=$?; " +
                "fi; " +
                "rm -f '" + tmpZip + "' " + MODULE_DIR + "/disable " + MODULE_DIR + "/remove; " +
                "exit $rc";

        String out = FanController.execRoot(cmd);
        cacheZip.delete();

        if (out == null) {
            res.success = false;
            res.message = "安装失败：Root 命令执行异常或超时";
            return res;
        }

        Properties meta = readBundledMeta(context);
        String sha = meta.getProperty("sha256", "").trim();
        if (!sha.isEmpty()) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putString(KEY_LAST_SHA256, sha)
                    .apply();
        }

        res.success = true;
        res.rebootRequired = true;
        res.message = "模块安装完成，重启设备后生效";
        return res;
    }
}
