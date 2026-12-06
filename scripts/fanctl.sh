#!/system/bin/sh
# Odin 2 Handheld Control backend for LineageOS 24.0 (QCS8550)
# Ported with official Odin 2 1.0.0.387 parameters (pserver + OdinSettings)

DIR="/data/adb/odin2-fan"
CFG="$DIR/config"
PIDFILE="$DIR/daemon.pid"
PWM="/sys/class/hwmon/hwmon0/pwm1"

mkdir -p "$DIR"

# --- Thermal trip management (fan-only trips; CPU/GPU throttle trips untouched) ---
mute_kernel_fan_trips() {
    for z in 14 15; do
        for t in 5 6 7 8 9 10 11; do
            echo 120000 > "/sys/class/thermal/thermal_zone${z}/trip_point_${t}_temp" 2>/dev/null
        done
    done
    for z in 33 34; do
        for t in 4 5 6 7 8 9 10 11; do
            echo 120000 > "/sys/class/thermal/thermal_zone${z}/trip_point_${t}_temp" 2>/dev/null
        done
    done
    for t in 2 3; do
        echo 120000 > "/sys/class/thermal/thermal_zone53/trip_point_${t}_temp" 2>/dev/null
    done
}

restore_kernel_fan_trips() {
    for z in 14 15; do
        echo 55000 > "/sys/class/thermal/thermal_zone${z}/trip_point_5_temp" 2>/dev/null
        echo 60000 > "/sys/class/thermal/thermal_zone${z}/trip_point_6_temp" 2>/dev/null
        echo 65000 > "/sys/class/thermal/thermal_zone${z}/trip_point_7_temp" 2>/dev/null
        echo 70000 > "/sys/class/thermal/thermal_zone${z}/trip_point_8_temp" 2>/dev/null
        echo 75000 > "/sys/class/thermal/thermal_zone${z}/trip_point_9_temp" 2>/dev/null
        echo 80000 > "/sys/class/thermal/thermal_zone${z}/trip_point_10_temp" 2>/dev/null
        echo 85000 > "/sys/class/thermal/thermal_zone${z}/trip_point_11_temp" 2>/dev/null
    done
    for z in 33 34; do
        echo 50000 > "/sys/class/thermal/thermal_zone${z}/trip_point_4_temp" 2>/dev/null
        echo 55000 > "/sys/class/thermal/thermal_zone${z}/trip_point_5_temp" 2>/dev/null
        echo 60000 > "/sys/class/thermal/thermal_zone${z}/trip_point_6_temp" 2>/dev/null
        echo 65000 > "/sys/class/thermal/thermal_zone${z}/trip_point_7_temp" 2>/dev/null
        echo 70000 > "/sys/class/thermal/thermal_zone${z}/trip_point_8_temp" 2>/dev/null
        echo 75000 > "/sys/class/thermal/thermal_zone${z}/trip_point_9_temp" 2>/dev/null
        echo 80000 > "/sys/class/thermal/thermal_zone${z}/trip_point_10_temp" 2>/dev/null
        echo 85000 > "/sys/class/thermal/thermal_zone${z}/trip_point_11_temp" 2>/dev/null
    done
    echo 43000 > "/sys/class/thermal/thermal_zone53/trip_point_2_temp" 2>/dev/null
    echo 45000 > "/sys/class/thermal/thermal_zone53/trip_point_3_temp" 2>/dev/null
}

# --- Telemetry helpers ---
read_temp_c() {
    v=$(cat "/sys/class/thermal/thermal_zone${1}/temp" 2>/dev/null)
    if [ -z "$v" ]; then echo 0; else echo $((v / 1000)); fi
}

get_max_cpu_c() {
    a=$(read_temp_c 14)
    b=$(read_temp_c 15)
    if [ "$a" -ge "$b" ]; then echo "$a"; else echo "$b"; fi
}

get_max_gpu_c() {
    a=$(read_temp_c 33)
    b=$(read_temp_c 34)
    if [ "$a" -ge "$b" ]; then echo "$a"; else echo "$b"; fi
}

get_soc_temp_c() {
    c=$(get_max_cpu_c)
    g=$(get_max_gpu_c)
    if [ "$c" -ge "$g" ]; then echo "$c"; else echo "$g"; fi
}

# --- Config persistence ---
load_cfg() {
    MODE="default"
    MANUAL_PWM="60"
    PERF="default"
    BYPASS="0"
    AUTO_BYPASS="0"
    if [ -f "$CFG" ]; then
        . "$CFG"
    fi
    [ -z "$MODE" ] && MODE="default"
    [ -z "$MANUAL_PWM" ] && MANUAL_PWM="60"
    [ -z "$PERF" ] && PERF="default"
    [ -z "$BYPASS" ] && BYPASS="0"
    [ -z "$AUTO_BYPASS" ] && AUTO_BYPASS="0"
}

save_cfg() {
    printf 'MODE=%s\nMANUAL_PWM=%s\nPERF=%s\nBYPASS=%s\nAUTO_BYPASS=%s\n' \
        "$MODE" "$MANUAL_PWM" "$PERF" "$BYPASS" "$AUTO_BYPASS" > "$CFG"
}

write_pwm() {
    val="$1"
    [ "$val" -lt 0 ] && val=0
    [ "$val" -gt 255 ] && val=255
    cur=$(cat "$PWM" 2>/dev/null)
    if [ "$cur" != "$val" ]; then
        echo "$val" > "$PWM" 2>/dev/null
    fi
}

# --- Official Odin 2 Performance Mode (exact pserver 1.0.0.387 parameters) ---
apply_perf() {
    p="$1"
    case "$p" in
        default)
            # LineageOS 24.0 stock defaults
            echo 556800 > /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq 2>/dev/null
            echo 2016000 > /sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq 2>/dev/null
            echo 614400 > /sys/devices/system/cpu/cpu3/cpufreq/scaling_min_freq 2>/dev/null
            echo 2803200 > /sys/devices/system/cpu/cpu3/cpufreq/scaling_max_freq 2>/dev/null
            echo 864000 > /sys/devices/system/cpu/cpu7/cpufreq/scaling_min_freq 2>/dev/null
            echo 3187200 > /sys/devices/system/cpu/cpu7/cpufreq/scaling_max_freq 2>/dev/null
            echo 124800000 > /sys/class/kgsl/kgsl-3d0/devfreq/min_freq 2>/dev/null
            echo 680000000 > /sys/class/kgsl/kgsl-3d0/devfreq/max_freq 2>/dev/null
            echo 547000 > /sys/devices/system/cpu/bus_dcvs/DDR/soc:qcom,memlat:ddr:gold/min_freq 2>/dev/null
            ;;
        standard)
            # Official Odin 2 Standard (Mode 0)
            echo 902400 > /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq 2>/dev/null
            echo 2016000 > /sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq 2>/dev/null
            echo 1651200 > /sys/devices/system/cpu/cpu3/cpufreq/scaling_min_freq 2>/dev/null
            echo 2803200 > /sys/devices/system/cpu/cpu3/cpufreq/scaling_max_freq 2>/dev/null
            echo 1843200 > /sys/devices/system/cpu/cpu7/cpufreq/scaling_min_freq 2>/dev/null
            echo 3187200 > /sys/devices/system/cpu/cpu7/cpufreq/scaling_max_freq 2>/dev/null
            echo 401000000 > /sys/class/kgsl/kgsl-3d0/devfreq/min_freq 2>/dev/null
            echo 680000000 > /sys/class/kgsl/kgsl-3d0/devfreq/max_freq 2>/dev/null
            echo 4224000 > /sys/devices/system/cpu/bus_dcvs/DDR/soc:qcom,memlat:ddr:gold/min_freq 2>/dev/null
            ;;
        performance)
            # Official Odin 2 Performance (Mode 1)
            echo 1228800 > /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq 2>/dev/null
            echo 2016000 > /sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq 2>/dev/null
            echo 2054400 > /sys/devices/system/cpu/cpu3/cpufreq/scaling_min_freq 2>/dev/null
            echo 2803200 > /sys/devices/system/cpu/cpu3/cpufreq/scaling_max_freq 2>/dev/null
            echo 2476800 > /sys/devices/system/cpu/cpu7/cpufreq/scaling_min_freq 2>/dev/null
            echo 3187200 > /sys/devices/system/cpu/cpu7/cpufreq/scaling_max_freq 2>/dev/null
            echo 680000000 > /sys/class/kgsl/kgsl-3d0/devfreq/min_freq 2>/dev/null
            echo 680000000 > /sys/class/kgsl/kgsl-3d0/devfreq/max_freq 2>/dev/null
            echo 4224000 > /sys/devices/system/cpu/bus_dcvs/DDR/soc:qcom,memlat:ddr:gold/min_freq 2>/dev/null
            ;;
        high)
            # Official Odin 2 High Performance (Mode 2)
            echo 2016000 > /sys/devices/system/cpu/cpu0/cpufreq/scaling_min_freq 2>/dev/null
            echo 2016000 > /sys/devices/system/cpu/cpu0/cpufreq/scaling_max_freq 2>/dev/null
            echo 2803200 > /sys/devices/system/cpu/cpu3/cpufreq/scaling_min_freq 2>/dev/null
            echo 2803200 > /sys/devices/system/cpu/cpu3/cpufreq/scaling_max_freq 2>/dev/null
            echo 3187200 > /sys/devices/system/cpu/cpu7/cpufreq/scaling_min_freq 2>/dev/null
            echo 3187200 > /sys/devices/system/cpu/cpu7/cpufreq/scaling_max_freq 2>/dev/null
            echo 680000000 > /sys/class/kgsl/kgsl-3d0/devfreq/min_freq 2>/dev/null
            echo 680000000 > /sys/class/kgsl/kgsl-3d0/devfreq/max_freq 2>/dev/null
            echo 4224000 > /sys/devices/system/cpu/bus_dcvs/DDR/soc:qcom,memlat:ddr:gold/min_freq 2>/dev/null
            ;;
    esac
}

# --- Official Odin 2 Charging Separation / Bypass Charging ---
apply_bypass_hw() {
    en="$1"
    if [ "$en" = "1" ]; then
        # Official OdinSettings.NativeSettings.setChargingChange(true)
        cur_r=$(cat /sys/class/qcom-battery/restrict_chg 2>/dev/null)
        cur_c=$(cat /sys/class/qcom-battery/restrict_cur 2>/dev/null)
        if [ "$cur_r" != "1" ] || [ "$cur_c" != "0" ]; then
            echo 0 > /sys/class/qcom-battery/restrict_cur 2>/dev/null
            echo 1 > /sys/class/qcom-battery/restrict_chg 2>/dev/null
        fi
    else
        cur_r=$(cat /sys/class/qcom-battery/restrict_chg 2>/dev/null)
        cur_e=$(cat /sys/class/qcom-battery/charging_enabled 2>/dev/null)
        if [ "$cur_r" != "0" ] || [ "$cur_e" != "1" ]; then
            echo 12000000 > /sys/class/qcom-battery/restrict_cur 2>/dev/null
            echo 0 > /sys/class/qcom-battery/restrict_chg 2>/dev/null
            echo 1 > /sys/class/qcom-battery/charging_enabled 2>/dev/null
        fi
    fi
}

evaluate_bypass() {
    # Manual bypass takes precedence; otherwise evaluate official auto threshold (>= limit -> ON, < 10% -> OFF)
    if [ "$BYPASS" = "1" ]; then
        apply_bypass_hw 1
        return
    fi
    if [ "$AUTO_BYPASS" -gt 0 ] 2>/dev/null; then
        cap=$(cat /sys/class/power_supply/battery/capacity 2>/dev/null)
        [ -z "$cap" ] && cap=50
        if [ "$cap" -ge "$AUTO_BYPASS" ]; then
            apply_bypass_hw 1
        elif [ "$cap" -lt 10 ]; then
            apply_bypass_hw 0
        fi
    else
        apply_bypass_hw 0
    fi
}

stop_daemon() {
    if [ -f "$PIDFILE" ]; then
        oldpid=$(cat "$PIDFILE" 2>/dev/null)
        if [ -n "$oldpid" ] && kill -0 "$oldpid" 2>/dev/null; then
            kill "$oldpid" 2>/dev/null
        fi
        rm -f "$PIDFILE"
    fi
}

need_daemon() {
    [ "$MODE" != "default" ] && return 0
    [ "$PERF" != "default" ] && return 0
    [ "$BYPASS" = "1" ] && return 0
    [ "$AUTO_BYPASS" -gt 0 ] 2>/dev/null && return 0
    return 1
}

ensure_daemon() {
    if ! need_daemon; then
        stop_daemon
        return
    fi
    if [ -f "$PIDFILE" ]; then
        p=$(cat "$PIDFILE" 2>/dev/null)
        if [ -n "$p" ] && kill -0 "$p" 2>/dev/null; then
            return
        fi
    fi
    nohup /system/bin/sh "$0" daemon </dev/null >/dev/null 2>&1 &
}

run_daemon() {
    echo $$ > "$PIDFILE"
    last_level=0
    emergency=0
    tick=0

    while true; do
        load_cfg
        if ! need_daemon; then
            rm -f "$PIDFILE"
            exit 0
        fi

        # 1. Bypass charging guard (every loop)
        evaluate_bypass

        # 2. Performance mode guard (re-assert every 4s in case perf-hal overrides)
        if [ "$PERF" != "default" ] && [ $((tick % 2)) -eq 0 ]; then
            apply_perf "$PERF"
        fi

        # 3. Fan control (when not default)
        if [ "$MODE" != "default" ]; then
            t=$(get_soc_temp_c)

            if [ "$t" -ge 92 ]; then
                emergency=1
            elif [ "$emergency" -eq 1 ] && [ "$t" -le 82 ]; then
                emergency=0
            fi

            if [ "$emergency" -eq 1 ]; then
                write_pwm 145
            else
                case "$MODE" in
                    off)
                        write_pwm 0
                        last_level=0
                        ;;
                    manual)
                        write_pwm "$MANUAL_PWM"
                        ;;
                    quiet)
                        # Anti-whine quiet profile (below Odin 2 whine zone, max 75)
                        if [ "$t" -ge 86 ]; then lvl=4
                        elif [ "$t" -ge 78 ] || { [ "$last_level" -ge 3 ] && [ "$t" -ge 74 ]; }; then lvl=3
                        elif [ "$t" -ge 70 ] || { [ "$last_level" -ge 2 ] && [ "$t" -ge 66 ]; }; then lvl=2
                        elif [ "$t" -ge 62 ] || { [ "$last_level" -ge 1 ] && [ "$t" -ge 58 ]; }; then lvl=1
                        else lvl=0
                        fi
                        last_level=$lvl
                        case "$lvl" in
                            0) write_pwm 0 ;;
                            1) write_pwm 42 ;;
                            2) write_pwm 58 ;;
                            3) write_pwm 75 ;;
                            4) write_pwm 100 ;;
                        esac
                        ;;
                    smart)
                        # Official Q9Fan formula: pct = 1.51*T - 28 mapped onto 0..175 (with <50C silent & 3C hysteresis)
                        if [ "$t" -ge 85 ]; then
                            write_pwm 175
                            last_level=5
                        elif [ "$t" -ge 50 ] || { [ "$last_level" -ge 1 ] && [ "$t" -ge 47 ]; }; then
                            # pct100 = 151*t - 2800; pwm = pct100 * 175 / 10000
                            pct100=$((151 * t - 2800))
                            [ "$pct100" -lt 2400 ] && pct100=2400
                            [ "$pct100" -gt 10000 ] && pct100=10000
                            target=$((pct100 * 175 / 10000))
                            write_pwm "$target"
                            last_level=1
                        else
                            write_pwm 0
                            last_level=0
                        fi
                        ;;
                    sport)
                        # Official Q9Fan Sport = getSmartMax() -> 175 (full official smart ceiling)
                        write_pwm 175
                        last_level=5
                        ;;
                esac
            fi
        fi

        tick=$((tick + 1))
        sleep 2
    done
}

cmd="$1"
case "$cmd" in
    set|set_fan)
        load_cfg
        new_mode="$2"
        new_pwm="$3"
        [ -n "$new_pwm" ] && MANUAL_PWM="$new_pwm"
        case "$new_mode" in
            off|quiet|smart|sport|manual|default) MODE="$new_mode" ;;
            *) echo "invalid fan mode: $new_mode"; exit 1 ;;
        esac
        save_cfg
        if [ "$MODE" = "default" ]; then
            restore_kernel_fan_trips
        else
            mute_kernel_fan_trips
            case "$MODE" in
                off) write_pwm 0 ;;
                manual) write_pwm "$MANUAL_PWM" ;;
                quiet) write_pwm 0 ;;
                smart) write_pwm 42 ;;
                sport) write_pwm 175 ;;
            esac
        fi
        ensure_daemon
        echo "OK"
        ;;
    set_perf)
        load_cfg
        new_perf="$2"
        case "$new_perf" in
            default|standard|performance|high) PERF="$new_perf" ;;
            *) echo "invalid perf mode: $new_perf"; exit 1 ;;
        esac
        save_cfg
        apply_perf "$PERF"
        ensure_daemon
        echo "OK"
        ;;
    set_bypass)
        load_cfg
        new_b="$2"
        case "$new_b" in
            0|1) BYPASS="$new_b" ;;
            *) echo "invalid bypass: $new_b"; exit 1 ;;
        esac
        save_cfg
        evaluate_bypass
        ensure_daemon
        echo "OK"
        ;;
    set_auto_bypass)
        load_cfg
        new_ab="$2"
        case "$new_ab" in
            0|60|70|80|90) AUTO_BYPASS="$new_ab" ;;
            *) echo "invalid auto_bypass: $new_ab"; exit 1 ;;
        esac
        save_cfg
        if [ "$AUTO_BYPASS" = "0" ] && [ "$BYPASS" = "0" ]; then
            apply_bypass_hw 0
        else
            evaluate_bypass
        fi
        ensure_daemon
        echo "OK"
        ;;
    daemon)
        run_daemon
        ;;
    status)
        load_cfg
        pwm_now=$(cat "$PWM" 2>/dev/null); [ -z "$pwm_now" ] && pwm_now=0
        cpu_c=$(get_max_cpu_c)
        gpu_c=$(get_max_gpu_c)
        usb_c=$(read_temp_c 53)
        batt_pct=$(cat /sys/class/power_supply/battery/capacity 2>/dev/null); [ -z "$batt_pct" ] && batt_pct=0
        batt_ua=$(cat /sys/class/power_supply/battery/current_now 2>/dev/null); [ -z "$batt_ua" ] && batt_ua=0
        batt_ma=$((batt_ua / 1000))
        usb_on=$(cat /sys/class/power_supply/usb/online 2>/dev/null); [ -z "$usb_on" ] && usb_on=0
        usb_ua=$(cat /sys/class/power_supply/usb/current_now 2>/dev/null); [ -z "$usb_ua" ] && usb_ua=0
        usb_ma=$((usb_ua / 1000))
        r_chg=$(cat /sys/class/qcom-battery/restrict_chg 2>/dev/null); [ -z "$r_chg" ] && r_chg=0
        chg_en=$(cat /sys/class/qcom-battery/charging_enabled 2>/dev/null); [ -z "$chg_en" ] && chg_en=1
        bypass_active=0
        if [ "$r_chg" = "1" ] || [ "$chg_en" = "0" ]; then bypass_active=1; fi
        c0=$(cat /sys/devices/system/cpu/cpu0/cpufreq/scaling_cur_freq 2>/dev/null); [ -z "$c0" ] && c0=0
        c3=$(cat /sys/devices/system/cpu/cpu3/cpufreq/scaling_cur_freq 2>/dev/null); [ -z "$c3" ] && c3=0
        c7=$(cat /sys/devices/system/cpu/cpu7/cpufreq/scaling_cur_freq 2>/dev/null); [ -z "$c7" ] && c7=0
        gf=$(cat /sys/class/kgsl/kgsl-3d0/devfreq/cur_freq 2>/dev/null); [ -z "$gf" ] && gf=0
        hdmi_st=$(cat /sys/class/drm/card0-DSI-2/status 2>/dev/null); [ -z "$hdmi_st" ] && hdmi_st="unknown"
        dpid=0
        if [ -f "$PIDFILE" ]; then
            p=$(cat "$PIDFILE" 2>/dev/null)
            if [ -n "$p" ] && kill -0 "$p" 2>/dev/null; then dpid="$p"; fi
        fi
        echo "mode=$MODE"
        echo "manual=$MANUAL_PWM"
        echo "pwm=$pwm_now"
        echo "perf=$PERF"
        echo "bypass=$BYPASS"
        echo "auto_bypass=$AUTO_BYPASS"
        echo "bypass_active=$bypass_active"
        echo "cpu_c=$cpu_c"
        echo "gpu_c=$gpu_c"
        echo "usb_c=$usb_c"
        echo "batt_pct=$batt_pct"
        echo "batt_ma=$batt_ma"
        echo "usb_online=$usb_on"
        echo "usb_ma=$usb_ma"
        echo "cpu0_mhz=$((c0 / 1000))"
        echo "cpu3_mhz=$((c3 / 1000))"
        echo "cpu7_mhz=$((c7 / 1000))"
        echo "gpu_mhz=$((gf / 1000000))"
        echo "hdmi_status=$hdmi_st"
        echo "daemon=$dpid"
        ;;
    stop)
        MODE="default"; MANUAL_PWM="60"; PERF="default"; BYPASS="0"; AUTO_BYPASS="0"
        save_cfg
        stop_daemon
        restore_kernel_fan_trips
        apply_perf default
        apply_bypass_hw 0
        echo "OK"
        ;;
    *)
        echo "Usage: $0 {set_fan|set_perf|set_bypass|set_auto_bypass|status|stop}"
        exit 1
        ;;
esac
