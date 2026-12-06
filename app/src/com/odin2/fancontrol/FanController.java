package com.odin2.fancontrol;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;

public final class FanController {
    public static final String SCRIPT = "/data/adb/odin2-fan/fanctl.sh";

    public static final class Status {
        public boolean rootOk = false;
        public String mode = "default";
        public int manualPwm = 60;
        public int pwm = 0;
        public String perf = "default";
        public boolean bypass = false;
        public int autoBypass = 0;
        public boolean bypassActive = false;
        public int cpuC = 0;
        public int gpuC = 0;
        public int usbC = 0;
        public int battPct = 0;
        public int battMa = 0;
        public boolean usbOnline = false;
        public int usbMa = 0;
        public int cpu0Mhz = 0;
        public int cpu3Mhz = 0;
        public int cpu7Mhz = 0;
        public int gpuMhz = 0;
        public String hdmiStatus = "disconnected";
        public int daemonPid = 0;
    }

    private FanController() {}

    public static String execRoot(String cmd) {
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-c", cmd)
                    .redirectErrorStream(true)
                    .start();
            StringBuilder sb = new StringBuilder();
            try (BufferedReader br = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                String line;
                while ((line = br.readLine()) != null) {
                    sb.append(line).append('\n');
                }
            }
            if (!p.waitFor(4, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                return null;
            }
            if (p.exitValue() != 0) {
                return null;
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        } finally {
            if (p != null) {
                p.destroy();
            }
        }
    }

    public static Status getStatus() {
        Status st = new Status();
        String out = execRoot("/system/bin/sh " + SCRIPT + " status");
        if (out == null || !out.contains("mode=")) {
            st.rootOk = false;
            return st;
        }
        st.rootOk = true;
        for (String line : out.split("\n")) {
            int eq = line.indexOf('=');
            if (eq <= 0) continue;
            String k = line.substring(0, eq).trim();
            String v = line.substring(eq + 1).trim();
            try {
                switch (k) {
                    case "mode": st.mode = v; break;
                    case "manual": st.manualPwm = Integer.parseInt(v); break;
                    case "pwm": st.pwm = Integer.parseInt(v); break;
                    case "perf": st.perf = v; break;
                    case "bypass": st.bypass = "1".equals(v); break;
                    case "auto_bypass": st.autoBypass = Integer.parseInt(v); break;
                    case "bypass_active": st.bypassActive = "1".equals(v); break;
                    case "cpu_c": st.cpuC = Integer.parseInt(v); break;
                    case "gpu_c": st.gpuC = Integer.parseInt(v); break;
                    case "usb_c": st.usbC = Integer.parseInt(v); break;
                    case "batt_pct": st.battPct = Integer.parseInt(v); break;
                    case "batt_ma": st.battMa = Integer.parseInt(v); break;
                    case "usb_online": st.usbOnline = "1".equals(v); break;
                    case "usb_ma": st.usbMa = Integer.parseInt(v); break;
                    case "cpu0_mhz": st.cpu0Mhz = Integer.parseInt(v); break;
                    case "cpu3_mhz": st.cpu3Mhz = Integer.parseInt(v); break;
                    case "cpu7_mhz": st.cpu7Mhz = Integer.parseInt(v); break;
                    case "gpu_mhz": st.gpuMhz = Integer.parseInt(v); break;
                    case "hdmi_status": st.hdmiStatus = v; break;
                    case "daemon": st.daemonPid = Integer.parseInt(v); break;
                }
            } catch (NumberFormatException ignored) {}
        }
        return st;
    }

    public static boolean setFanMode(String mode, int manualPwm) {
        int clamped = Math.max(0, Math.min(255, manualPwm));
        String out = execRoot("/system/bin/sh " + SCRIPT + " set_fan " + mode + " " + clamped);
        return out != null && out.contains("OK");
    }

    public static boolean setPerfMode(String perf) {
        String out = execRoot("/system/bin/sh " + SCRIPT + " set_perf " + perf);
        return out != null && out.contains("OK");
    }

    public static boolean setBypass(boolean enabled) {
        String out = execRoot("/system/bin/sh " + SCRIPT + " set_bypass " + (enabled ? "1" : "0"));
        return out != null && out.contains("OK");
    }

    public static boolean setAutoBypass(int threshold) {
        String out = execRoot("/system/bin/sh " + SCRIPT + " set_auto_bypass " + threshold);
        return out != null && out.contains("OK");
    }

    public static String modeLabel(String mode) {
        if (mode == null) return "系统默认";
        switch (mode) {
            case "off": return "关闭";
            case "quiet": return "静音";
            case "smart": return "智能";
            case "sport": return "运动";
            case "manual": return "手动";
            default: return "系统默认";
        }
    }

    public static String perfLabel(String perf) {
        if (perf == null) return "系统默认";
        switch (perf) {
            case "standard": return "标准";
            case "performance": return "性能";
            case "high": return "高性能";
            default: return "系统默认";
        }
    }

    public static String modeDescription(String mode) {
        if (mode == null) return "";
        switch (mode) {
            case "off":
                return "关闭：风扇完全停转（仅当 SoC 达到 92°C 时应急降温）。";
            case "quiet":
                return "静音：62°C 以下停转，62–85°C 轻柔运转（PWM 42–75），避开高频啸叫区。";
            case "smart":
                return "智能（官方 Q9Fan 曲线）：50°C 起按官方斜率平滑升至 85°C 满速（PWM 175），带回差防抖。";
            case "sport":
                return "运动（官方满速）：固定在官方高转速上限（PWM 175）持续强冷。";
            case "manual":
                return "手动：固定在你指定的 PWM 占空比运行（0–255），可精确避开共振点。";
            default:
                return "系统默认：恢复 LineageOS 原生内核温控阈值（50–85°C 自动 0–8 档）。";
        }
    }

    public static String perfDescription(String perf) {
        if (perf == null) return "";
        switch (perf) {
            case "standard":
                return "官方标准（Mode 0）：CPU 保底 0.90 / 1.65 / 1.84 GHz，GPU 401–680 MHz，DDR 4224 MHz。";
            case "performance":
                return "官方性能（Mode 1）：CPU 保底 1.23 / 2.05 / 2.48 GHz，GPU 锁 680 MHz，DDR 4224 MHz。";
            case "high":
                return "官方高性能（Mode 2）：CPU 全核锁满 2.02 / 2.80 / 3.19 GHz，GPU 锁 680 MHz，DDR 4224 MHz。";
            default:
                return "系统默认：LineageOS 原生动态调频（CPU 0.56 / 0.61 / 0.86 GHz 起，GPU 125–680 MHz，最省电）。";
        }
    }
}
