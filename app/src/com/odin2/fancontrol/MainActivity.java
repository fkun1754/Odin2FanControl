package com.odin2.fancontrol;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler ui = new Handler(Looper.getMainLooper());

    private TextView tvDaemonBadge;
    private TextView tvHdmiBadge;
    private TextView tvRootAlert;
    private TextView tvPwmValue;
    private TextView tvSocTemp;
    private TextView tvBattInfo;
    private TextView tvFreqLine;
    private TextView tvBypassState;
    private TextView tvPerfDesc;
    private TextView tvModeDesc;
    private TextView tvManualReadout;
    private Button btnBypassToggle;
    private SeekBar seekManualPwm;
    private TextView tvHdmiModuleState;
    private TextView tvHdmiModuleDetail;
    private Button btnHdmiModuleReinstall;
    private boolean hdmiModuleBusy = false;

    private final Map<String, Button> fanButtons = new LinkedHashMap<>();
    private final Map<String, Button> perfButtons = new LinkedHashMap<>();
    private final Map<Integer, Button> autoBypassButtons = new LinkedHashMap<>();

    private String currentMode = "default";
    private int currentManualPwm = 60;
    private String currentPerf = "default";
    private boolean currentBypass = false;
    private int currentAutoBypass = 0;

    private boolean userDragging = false;
    private boolean active = false;

    private final Runnable pollTask = new Runnable() {
        @Override
        public void run() {
            if (!active) return;
            refreshStatus();
            ui.postDelayed(this, 1500);
        }
    };

    private final Runnable sliderApplyTask = () -> applyFan("manual", currentManualPwm);

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        bindViews();
        checkAndAutoInstallHdmiModule();
    }

    @Override
    protected void onResume() {
        super.onResume();
        active = true;
        ui.removeCallbacks(pollTask);
        ui.post(pollTask);
    }

    @Override
    protected void onPause() {
        super.onPause();
        active = false;
        ui.removeCallbacks(pollTask);
        ui.removeCallbacks(sliderApplyTask);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        io.shutdownNow();
    }

    private void bindViews() {
        tvDaemonBadge = findViewById(R.id.tvDaemonBadge);
        tvHdmiBadge = findViewById(R.id.tvHdmiBadge);
        tvRootAlert = findViewById(R.id.tvRootAlert);
        tvPwmValue = findViewById(R.id.tvPwmValue);
        tvSocTemp = findViewById(R.id.tvSocTemp);
        tvBattInfo = findViewById(R.id.tvBattInfo);
        tvFreqLine = findViewById(R.id.tvFreqLine);
        tvBypassState = findViewById(R.id.tvBypassState);
        tvPerfDesc = findViewById(R.id.tvPerfDesc);
        tvModeDesc = findViewById(R.id.tvModeDesc);
        tvManualReadout = findViewById(R.id.tvManualReadout);
        btnBypassToggle = findViewById(R.id.btnBypassToggle);
        seekManualPwm = findViewById(R.id.seekManualPwm);
        tvHdmiModuleState = findViewById(R.id.tvHdmiModuleState);
        tvHdmiModuleDetail = findViewById(R.id.tvHdmiModuleDetail);
        btnHdmiModuleReinstall = findViewById(R.id.btnHdmiModuleReinstall);
        if (btnHdmiModuleReinstall != null) {
            btnHdmiModuleReinstall.setOnClickListener(v -> reinstallHdmiModule());
        }

        fanButtons.put("off", findViewById(R.id.btnModeOff));
        fanButtons.put("quiet", findViewById(R.id.btnModeQuiet));
        fanButtons.put("smart", findViewById(R.id.btnModeSmart));
        fanButtons.put("sport", findViewById(R.id.btnModeSport));
        fanButtons.put("manual", findViewById(R.id.btnModeManual));
        fanButtons.put("default", findViewById(R.id.btnModeDefault));

        for (Map.Entry<String, Button> e : fanButtons.entrySet()) {
            final String mode = e.getKey();
            e.getValue().setOnClickListener(v -> applyFan(mode, currentManualPwm));
        }

        perfButtons.put("default", findViewById(R.id.btnPerfDefault));
        perfButtons.put("standard", findViewById(R.id.btnPerfStandard));
        perfButtons.put("performance", findViewById(R.id.btnPerfPerformance));
        perfButtons.put("high", findViewById(R.id.btnPerfHigh));

        for (Map.Entry<String, Button> e : perfButtons.entrySet()) {
            final String perf = e.getKey();
            e.getValue().setOnClickListener(v -> applyPerf(perf));
        }

        btnBypassToggle.setOnClickListener(v -> applyBypass(!currentBypass));

        autoBypassButtons.put(0, findViewById(R.id.btnAuto0));
        autoBypassButtons.put(60, findViewById(R.id.btnAuto60));
        autoBypassButtons.put(70, findViewById(R.id.btnAuto70));
        autoBypassButtons.put(80, findViewById(R.id.btnAuto80));
        autoBypassButtons.put(90, findViewById(R.id.btnAuto90));

        for (Map.Entry<Integer, Button> e : autoBypassButtons.entrySet()) {
            final int th = e.getKey();
            e.getValue().setOnClickListener(v -> applyAutoBypass(th));
        }

        findViewById(R.id.btnPreset0).setOnClickListener(v -> applyManualPreset(0));
        findViewById(R.id.btnPreset50).setOnClickListener(v -> applyManualPreset(50));
        findViewById(R.id.btnPreset85).setOnClickListener(v -> applyManualPreset(85));
        findViewById(R.id.btnPreset120).setOnClickListener(v -> applyManualPreset(120));
        findViewById(R.id.btnPreset175).setOnClickListener(v -> applyManualPreset(175));

        seekManualPwm.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                currentManualPwm = progress;
                updateManualReadout(progress);
                if (fromUser) {
                    ui.removeCallbacks(sliderApplyTask);
                    ui.postDelayed(sliderApplyTask, 120);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
                userDragging = true;
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                userDragging = false;
                ui.removeCallbacks(sliderApplyTask);
                applyFan("manual", seekBar.getProgress());
            }
        });

        updateManualReadout(currentManualPwm);
        updateButtonStyles();
    }

    private void applyManualPreset(int pwm) {
        currentManualPwm = pwm;
        seekManualPwm.setProgress(pwm);
        updateManualReadout(pwm);
        applyFan("manual", pwm);
    }

    private void applyFan(String mode, int manualPwm) {
        currentMode = mode;
        currentManualPwm = manualPwm;
        updateButtonStyles();
        io.execute(() -> {
            boolean ok = FanController.setFanMode(mode, manualPwm);
            FanController.Status st = FanController.getStatus();
            ui.post(() -> renderStatus(st, ok));
        });
    }

    private void applyPerf(String perf) {
        currentPerf = perf;
        updateButtonStyles();
        io.execute(() -> {
            boolean ok = FanController.setPerfMode(perf);
            FanController.Status st = FanController.getStatus();
            ui.post(() -> renderStatus(st, ok));
        });
    }

    private void applyBypass(boolean enabled) {
        currentBypass = enabled;
        updateButtonStyles();
        io.execute(() -> {
            boolean ok = FanController.setBypass(enabled);
            FanController.Status st = FanController.getStatus();
            ui.post(() -> renderStatus(st, ok));
        });
    }

    private void applyAutoBypass(int threshold) {
        currentAutoBypass = threshold;
        updateButtonStyles();
        io.execute(() -> {
            boolean ok = FanController.setAutoBypass(threshold);
            FanController.Status st = FanController.getStatus();
            ui.post(() -> renderStatus(st, ok));
        });
    }

    private void refreshStatus() {
        io.execute(() -> {
            FanController.Status st = FanController.getStatus();
            ui.post(() -> renderStatus(st, st.rootOk));
        });
    }

    private void renderStatus(FanController.Status st, boolean ok) {
        if (!st.rootOk || !ok) {
            tvRootAlert.setVisibility(View.VISIBLE);
            tvDaemonBadge.setText("未授权 Root");
            tvDaemonBadge.setTextColor(getColor(R.color.danger_red));
            return;
        }
        tvRootAlert.setVisibility(View.GONE);
        currentMode = st.mode;
        currentPerf = st.perf;
        currentBypass = st.bypass;
        currentAutoBypass = st.autoBypass;
        if (!userDragging) {
            currentManualPwm = st.manualPwm;
            seekManualPwm.setProgress(st.manualPwm);
            updateManualReadout(st.manualPwm);
        }
        updateButtonStyles();

        int pct = Math.round(st.pwm * 100f / 255f);
        tvPwmValue.setText(st.pwm == 0 ? "停转 (0)" : (pct + "% (" + st.pwm + ")"));

        tvSocTemp.setText(st.cpuC + "°C / " + st.gpuC + "°C");
        int maxT = Math.max(st.cpuC, st.gpuC);
        tvSocTemp.setTextColor(maxT >= 82 ? getColor(R.color.danger_red)
                : (maxT >= 68 ? getColor(R.color.warn_amber) : getColor(R.color.text_primary)));

        String sign = st.battMa > 0 ? "+" : "";
        tvBattInfo.setText(st.battPct + "% · " + sign + st.battMa + "mA");
        tvBattInfo.setTextColor(st.bypassActive ? getColor(R.color.accent_green) : getColor(R.color.text_primary));

        tvFreqLine.setText("CPU " + st.cpu0Mhz + " / " + st.cpu3Mhz + " / " + st.cpu7Mhz
                + " MHz   ·   GPU " + st.gpuMhz + " MHz   ·   USB " + st.usbC + "°C");

        if (st.bypassActive) {
            tvBypassState.setText(st.usbOnline ? ("硬件旁路生效中 (USB " + st.usbMa + "mA)") : "旁路已就绪 (未插电源)");
            tvBypassState.setTextColor(getColor(R.color.accent_green));
        } else {
            tvBypassState.setText(st.usbOnline ? ("正常充电中 (USB " + st.usbMa + "mA)") : "未插电源");
            tvBypassState.setTextColor(getColor(R.color.text_secondary));
        }

        if ("connected".equalsIgnoreCase(st.hdmiStatus)) {
            tvHdmiBadge.setText("Micro-HDMI 已连接");
            tvHdmiBadge.setTextColor(getColor(R.color.accent_green));
        } else {
            tvHdmiBadge.setText("Micro-HDMI 未连接");
            tvHdmiBadge.setTextColor(getColor(R.color.text_secondary));
        }

        if (st.daemonPid > 0) {
            tvDaemonBadge.setText("运行中 · " + FanController.perfLabel(st.perf) + " / " + FanController.modeLabel(st.mode));
            tvDaemonBadge.setTextColor(getColor(R.color.accent_green));
        } else {
            tvDaemonBadge.setText("系统原生模式");
            tvDaemonBadge.setTextColor(getColor(R.color.text_secondary));
        }
    }

    private void updateManualReadout(int pwm) {
        int pct = Math.round(pwm * 100f / 255f);
        tvManualReadout.setText("PWM " + pwm + " (" + pct + "%)");
    }

    private void styleToggleButton(Button b, boolean selected) {
        b.setBackgroundResource(selected ? R.drawable.bg_btn_selected : R.drawable.bg_btn_normal);
        b.setTextColor(getColor(selected ? R.color.on_accent : R.color.text_primary));
    }

    private void updateButtonStyles() {
        for (Map.Entry<String, Button> e : fanButtons.entrySet()) {
            styleToggleButton(e.getValue(), e.getKey().equals(currentMode));
        }
        tvModeDesc.setText(FanController.modeDescription(currentMode));

        for (Map.Entry<String, Button> e : perfButtons.entrySet()) {
            styleToggleButton(e.getValue(), e.getKey().equals(currentPerf));
        }
        tvPerfDesc.setText(FanController.perfDescription(currentPerf));

        styleToggleButton(btnBypassToggle, currentBypass);
        btnBypassToggle.setText(currentBypass ? R.string.bypass_on : R.string.bypass_off);

        for (Map.Entry<Integer, Button> e : autoBypassButtons.entrySet()) {
            styleToggleButton(e.getValue(), e.getKey() == currentAutoBypass);
        }
    }

    private void checkAndAutoInstallHdmiModule() {
        io.execute(() -> {
            HdmiModuleManager.InstallResult autoRes = HdmiModuleManager.autoInstallIfNeeded(this);
            HdmiModuleManager.ModuleStatus st = HdmiModuleManager.inspectStatus(this);
            String note = autoRes != null ? autoRes.message : null;
            ui.post(() -> renderHdmiModuleStatus(st, note));
        });
    }

    private void reinstallHdmiModule() {
        if (hdmiModuleBusy) return;
        hdmiModuleBusy = true;
        btnHdmiModuleReinstall.setEnabled(false);
        tvHdmiModuleState.setText("安装中...");
        tvHdmiModuleState.setTextColor(getColor(R.color.warn_amber));
        tvHdmiModuleDetail.setText("正在通过 KernelSU 安装 Micro-HDMI 修复模块...");

        io.execute(() -> {
            HdmiModuleManager.InstallResult res = HdmiModuleManager.installModule(this);
            HdmiModuleManager.ModuleStatus st = HdmiModuleManager.inspectStatus(this);
            ui.post(() -> {
                hdmiModuleBusy = false;
                btnHdmiModuleReinstall.setEnabled(true);
                renderHdmiModuleStatus(st, res.message);
            });
        });
    }

    private void renderHdmiModuleStatus(HdmiModuleManager.ModuleStatus st, String note) {
        switch (st.state) {
            case NO_ROOT:
                tvHdmiModuleState.setText("缺少 Root 权限");
                tvHdmiModuleState.setTextColor(getColor(R.color.danger_red));
                tvHdmiModuleDetail.setText("请在 KernelSU 管理器中授予 Root 权限后再检测或安装。");
                break;
            case NOT_INSTALLED:
                tvHdmiModuleState.setText("未安装");
                tvHdmiModuleState.setTextColor(getColor(R.color.warn_amber));
                tvHdmiModuleDetail.setText(note != null ? note : "未检测到 odin2-hdmi-fix 模块，可点击下方按钮安装。");
                break;
            case DISABLED:
                tvHdmiModuleState.setText("已禁用");
                tvHdmiModuleState.setTextColor(getColor(R.color.warn_amber));
                tvHdmiModuleDetail.setText("模块存在禁用或移除标记，点击下方按钮可重新安装并启用。");
                break;
            case PENDING_REBOOT:
                tvHdmiModuleState.setText("已安装（待重启生效）");
                tvHdmiModuleState.setTextColor(getColor(R.color.warn_amber));
                tvHdmiModuleDetail.setText(note != null ? note
                        : ("已安装版本 " + st.installedVersion + "，请重启设备使 Micro-HDMI 驱动挂载生效。"));
                break;
            case ACTIVE:
                tvHdmiModuleState.setText("已安装且已挂载生效");
                tvHdmiModuleState.setTextColor(getColor(R.color.accent_green));
                tvHdmiModuleDetail.setText("当前版本 " + st.installedVersion + " · KernelSU 模块挂载正常");
                break;
        }
    }
}
