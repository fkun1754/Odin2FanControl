# Odin2 掌机控制 (Odin2FanControl)

> 纯AI构建项目（Gemini 4 Hydrogen + AGY）  
> 交流 QQ 群：`869206374`

面向 AYN Odin2（Android / LineageOS + KernelSU）的本地控制工具，提供风扇调速、性能模式、旁路供电（充电分离）以及内置 Micro-HDMI 修复模块的自动/手动部署管理。

## 主要功能

- **实时硬件状态监控**：读取 CPU / GPU / USB 温度、电池电量与电流、CPU/GPU 实时频率、Micro-HDMI 连接状态与后台守护进程状态。
- **风扇控制与手动调速**：支持关闭、静音、智能、运动、手动 PWM（0–255 滑块及快捷预设）与系统默认模式。
- **性能模式切换**：支持系统默认、标准、性能、高性能模式，并提供快捷磁贴（Quick Settings Tile）。
- **旁路供电（充电分离）**：支持手动开关旁路供电，以及按电量阈值（60% / 70% / 80% / 90%）自动开启旁路供电。
- **内置 Micro-HDMI 修复模块（KernelSU）**：内置 `odin2-hdmi-fix` 模块包，启动时自动检测 KernelSU 环境与模块版本并按需部署，界面实时展示模块状态（未安装 / 已安装且已挂载生效 / 已安装待重启生效 / 缺少 Root 权限），支持手动重新安装。

## 本地构建

在 Windows PowerShell 下直接运行项目根目录的构建脚本（依赖 Android SDK Build-Tools 35 与 JDK 17）：

```powershell
.\build.ps1
```

---

# Odin2FanControl (English)

> Pure AI-built project (Gemini 4 Hydrogen + AGY)  
> QQ Group: `869206374`

A lightweight local control utility for AYN Odin2 (Android / LineageOS + KernelSU), providing fan curve/PWM control, performance profiles, bypass charging, and built-in KernelSU Micro-HDMI fix module deployment.

## Features

- **Real-time Hardware Telemetry**: Displays CPU/GPU/USB temperatures, battery level & current, CPU/GPU frequencies, Micro-HDMI connection state, and daemon status.
- **Fan Control & Manual PWM**: Supports Off, Quiet, Smart, Sport, Manual PWM (0–255 slider + presets), and System Default modes.
- **Performance Profiles**: Supports Default, Standard, Performance, and High Performance modes with Quick Settings Tiles.
- **Bypass Charging**: Manual toggle and automatic battery-threshold bypass charging (60% / 70% / 80% / 90%).
- **Built-in Micro-HDMI Fix Module (KernelSU)**: Bundles `odin2-hdmi-fix`, automatically checks and installs/updates via `ksud` when needed, displays live module status, and supports manual reinstallation.

## Build

Run `build.ps1` in Windows PowerShell (requires Android SDK Build-Tools 35 and JDK 17):

```powershell
.\build.ps1
```
