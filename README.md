> **Update:** This project has been rewritten in native **Rust + Win32 API** (~326 KB standalone EXE instead of ~120 MB).  
> New repository: https://github.com/DenisPaleha/digital-clock-win32

# Digital Clock Widget for Windows

![Kotlin](https://img.shields.io/badge/Kotlin-2.0%2B-7F52FF?logo=kotlin&logoColor=white)
![Compose Multiplatform](https://img.shields.io/badge/Compose%20Desktop-UI-4285F4?logo=jetpackcompose&logoColor=white)
![Platform](https://img.shields.io/badge/Platform-Windows%2010%2F11%20(x64)-0078D6?logo=windows&logoColor=white)
[![Download Latest Release](https://img.shields.io/github/v/release/DenisPaleha/DigitalClockWidget?label=Download%20ZIP&color=2EA44F)](https://github.com/DenisPaleha/DigitalClockWidget/releases/latest)

A lightweight, frameless seven-segment desktop clock widget for Windows built with **Kotlin** and **Compose Multiplatform**, featuring a two-stage idle mode, full-screen dimming, and OLED burn-in protection.

![Desktop Widget Preview](docs/screenshots/desktop-widget.png)

---

## Key Features

* **Custom Seven-Segment Canvas Renderer:** Crisp, scalable vector-style digital clock with customizable height (`50–350 dp`) and instant RGB/HEX color customization.
* **Built-in Screen Eyedropper:** Sample any pixel color directly from your desktop wallpaper or active windows with live preview.
* **Two-Stage Idle Mode:**
    1. **Reveal Overlay:** Smoothly fades the clock in above open windows after a configurable idle period (`1–30 min`).
    2. **Night Screen Dimmer:** Gradually dims the entire display to pure black while keeping the clock visible on top.
* **OLED Burn-in Protection:** After the screen reaches full dim, the widget applies a subtle orbital pixel shift (`5 px` radius) without altering your saved base coordinates.
* **Windows Integration:** System tray icon and menu, persistent local settings (`~/.digital-clock-widget/settings.properties`), Windows Registry (`HKCU\...\Run`) startup toggle, and a global `Ctrl + Alt + Q` exit shortcut.

---

## Settings & Customization

![Widget Settings](docs/screenshots/settings-panel.png)

---

## Download & Installation

1. Go to the **[Latest Release](https://github.com/DenisPaleha/DigitalClockWidget/releases/latest)** page and download `DigitalClockWidget-v1.0.2-win-x64.zip`.
2. Extract the archive to a permanent folder (for example, `C:\Apps\DigitalClockWidget\`).
   > **Note:** Keep `DigitalClockWidget.exe` together with the bundled `app` and `runtime` folders—no separate Java installation is required.
3. Run `DigitalClockWidget.exe`.

---

## Controls

* **Drag with Left Mouse Button:** Move the widget anywhere on screen (when position lock is disabled).
* **Right-Click on Widget or Tray Icon:** Open **Widget Settings**.
* **Double-Click on Widget** or press **`Ctrl + Alt + Q`**: Quit the application.

---

## How It Works

* **UI & Rendering:** Built with Compose Multiplatform for Desktop (`Skiko` / hardware-accelerated Canvas) inside an undecorated, click-draggable transparent AWT/Swing window.
* **Win32 Interop (JNA):**
    * Uses `user32.dll` (`GetLastInputInfo`) to track system-wide keyboard and mouse idle time accurately with minimal CPU overhead