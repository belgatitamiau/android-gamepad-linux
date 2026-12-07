<p align="right">
  <a href="../README.md">EN</a> | <a href="./README.es.md">ES</a> | <a href="./README.pt-BR.md">PT</a> | <a href="./README.ja.md">JA</a> | <strong>简</strong> | <a href="./README.zh-TW.md">繁</a> | <a href="./README.ru.md">RU</a> | <a href="./README.ko.md">KO</a>
</p>

<div align="center">
  <img src="../.github/assets/logo.png" alt="KairoPad" width="120">
  <h1>KairoPad</h1>
</div>

<p align="center">
  <em>把 Android 手机变成 PC 上的无线 Xbox 360 手柄——GameSir、Xbox、DualShock、8BitDo，你手上的手柄都能用。</em>
</p>

<p align="center">
  <a href="https://github.com/belgatitamiau/kairopad-wifi/releases"><img src="../.github/assets/badges/release.svg" alt="版本 1.3.1"></a>
  <img src="../.github/assets/badges/android.svg" alt="Android 7.0+">
  <img src="../.github/assets/badges/linux.svg" alt="Linux (uinput)">
  <img src="../.github/assets/badges/python.svg" alt="Python 3.11+">
  <img src="../.github/assets/badges/players.svg" alt="最多 4 名玩家">
  <img src="../.github/assets/badges/rumble.svg" alt="支持振动">
  <a href="LICENSE"><img src="../.github/assets/badges/license.svg" alt="MIT 许可证"></a>
</p>

<div align="center">
  <img src="../.github/assets/dashboard.png" alt="连接了两名玩家的 KairoPad 面板">
</div>

## 什么是 KairoPad？

KairoPad 把你已有的手柄变成 PC 上**真正的 Xbox 360 手柄**。手机通过 Wi-Fi 把输入发送给一个小型 Python 服务器，服务器再通过 Linux 的 `uinput` 注入输入——Steam 以及任何游戏或模拟器都能原生识别，无需安装驱动，也不需要 root。

专为沙发游戏设计：夹在手机上的伸缩手柄，或者手机能识别的任何蓝牙 / USB-OTG 手柄。

## 截图

<table>
  <tr>
    <td width="50%"><img src="../.github/assets/phone-connect.png" alt="带二维码配对的连接界面"></td>
    <td width="50%"><img src="../.github/assets/phone-player.png" alt="带电量条的玩家界面"></td>
  </tr>
  <tr>
    <td><img src="../.github/assets/phone-options.png" alt="带皮肤和开关的选项面板"></td>
    <td><img src="../.github/assets/phone-color.png" alt="自定义取色器"></td>
  </tr>
</table>

## 功能

**游玩**
- 最多支持 **4 名玩家**，每人一台手机，每台手机都有独立的虚拟手柄。
- 兼容**手机支持的任何手柄**：蓝牙、USB-OTG 或伸缩式（已用 GameSir X5 Lite 测试）。
- 游戏看到的是通过 `uinput` 创建的**真正的 Xbox 360 手柄**：Steam Input、XInput 游戏、模拟器，全都适用。
- Wi-Fi 短暂中断后**自动重连**（最多三次，间隔递增），并保留你的玩家编号。

**手感**
- **力反馈**：游戏中的振动按真实振幅和时长转发到手机的马达。
- **低延迟**：TCP_NODELAY，最高约 120 Hz 上报，在局域网内几乎察觉不到。

**个性化**
- 五种皮肤加一个**自定义取色器**，整套配色由你选择的色相生成。
- 皮肤颜色的**电量条**，熄屏时依然可见。
- **熄屏模式**：双击让屏幕全黑，同时保持输入。
- 电量与振动开关，跨启动保存。

**面板**
- 每位玩家的实时视图：摇杆、方向键、按钮、扳机和振动指示。
- 每位玩家的上报频率和虚拟设备节点（`/dev/input/eventXX`）。
- 连接与断开事件日志、二维码配对、可复制的地址。

## 支持的手柄

只要 Android 手机能识别，就能用——读取输入的是手机：

| 手柄 | 连接方式 | 状态 |
|---|---|---|
| GameSir X5 Lite | USB-C | 已测试 |
| Xbox / Xbox Elite | 蓝牙 | 预计可用 |
| DualShock 4 / DualSense | 蓝牙 | 预计可用 |
| 8BitDo | 蓝牙 | 预计可用 |
| Switch Pro | 蓝牙 | 预计可用 |

## 快速开始

1. **手机** —— 从 [Releases](https://github.com/belgatitamiau/kairopad-wifi/releases) 下载 APK 并安装。
2. **PC** —— 从同一个版本下载源码压缩包，解压后运行服务器：

   ```bash
   bash server/start.sh
   ```

   （或双击 `KairoPad.desktop`）。首次运行会自动安装 Python 依赖并打开面板。
3. **配对** —— 在手机上打开应用，扫描面板上的二维码，把手柄连到手机，开始游戏。

## 环境要求

**PC**：Linux 和 Python 3.11 或更新版本。`evdev` 会在首次运行时编译，因此可能需要编译器和 Python 头文件（Fedora 上是 `gcc` + `python3-devel`，Debian/Ubuntu 上是 `build-essential` + `python3-dev`）。

写入 `/dev/uinput` 需要一次性添加 udev 规则：

```bash
echo 'KERNEL=="uinput", MODE="0666"' | sudo tee /etc/udev/rules.d/99-uinput.rules
sudo udevadm control --reload-rules && sudo udevadm trigger
```

**手机**：Android 7.0 或更新版本。游戏时请让应用保持在前台：Android 不会把手柄输入交给后台应用，熄屏模式就是为了在屏幕全黑时让它保持运行。

**端口**：`60001/tcp` 用于手柄数据，`8080/tcp` 用于面板（若被占用会自动换一个空闲端口）。

## 工作原理

```mermaid
flowchart LR
    C[手柄] --> P[Android 应用]
    P -- "20 字节数据包 · TCP 60001" --> S[Python 服务器]
    S -- uinput --> V[虚拟 Xbox 360 手柄]
    V --> G[游戏 / Steam]
    G -- 力反馈 --> V
    V -- "EV_FF 播放" --> S
    S -- "「V」消息" --> P
    P --> H[手机振动]
    S -- "实时状态 · HTTP" --> D[Web 面板]
```

应用捕获手柄事件，把完整状态打包成固定的 20 字节数据包，每秒发送约 60 次。服务器通过 `uinput` 把每个数据包写入虚拟 Xbox 360 设备。反向通道传输振动命令，而一个 keepalive 字节让手机能发现 PC 已经消失，而不是以为还连着。

## 开发

```bash
# 服务器
server/.venv/bin/python -m pytest server/tests     # 数据包格式
server/.venv/bin/python server/tools/fftest.py     # 测试 0 号手柄的振动

# android
cd android && ./gradlew testDebugUnitTest           # 数据包格式
cd android && ./gradlew assembleDebug
```

### 面板开发模式

设计面板时，能直接指出元素会方便得多：

```bash
pnpm dev      # http://127.0.0.1:8090，笔记层 + 自动重载
pnpm notes    # 在终端列出笔记
```

按 **Anotar**（或 `Alt+N`），点击任意元素并写下要改什么。笔记保存在 `notes/dashboard-notes.json`，不进 git。

需要 JDK 17（Gradle 8.11.1 不支持 Java 25 及以上）和 Android SDK 34。

## 常见问题

**能在 PC 上用我的 GameSir 手柄吗？**
可以：把它连到手机，打开 KairoPad，扫描面板上的二维码。PC 会把它识别成普通的 Xbox 360 手柄。

**支持 Steam 吗？**
支持。它显示为 Xbox 360 控制器，Steam Input、大屏幕模式和任何游戏都会把它当作有线手柄。

**需要 root 吗？**
不需要。服务器以普通用户运行，只有一次性配置 `/dev/uinput` 的 udev 规则需要 sudo。

**为什么手机必须保持亮屏？**
Android 只把手柄输入交给处于焦点的应用。熄屏模式会在把屏幕涂黑的同时保持应用处于焦点。

**可以用多台手机吗？**
可以，最多四台，每台作为独立玩家。

**Windows 呢？**
计划通过 `vgamepad` / ViGEmBus 支持；当前版本面向 Linux。

## 隐私

所有数据都留在本地网络。应用和服务器不与任何外部服务通信，没有遥测，面板也不会从互联网加载任何内容。

## 致谢

- **Press Start 2P** 字体，作者 CodeMan38，SIL Open Font License。
- 连接音效来自免费的 *retro sounds FX* 音效包。
- 本仓库中的其他内容均为原创。

## 许可证

代码采用 [MIT](../LICENSE)。随附资源（字体、音效）保留各自的许可证。
