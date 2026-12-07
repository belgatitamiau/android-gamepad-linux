<p align="right">
  <a href="../README.md">EN</a> | <a href="./README.es.md">ES</a> | <a href="./README.pt-BR.md">PT</a> | <a href="./README.ja.md">JA</a> | <a href="./README.zh-CN.md">简</a> | <strong>繁</strong> | <a href="./README.ru.md">RU</a> | <a href="./README.ko.md">KO</a>
</p>

<div align="center">
  <img src="../.github/assets/logo.png" alt="KairoPad" width="120">
  <h1>KairoPad</h1>
</div>

<p align="center">
  <em>把 Android 手機變成 PC 上的無線 Xbox 360 手把——GameSir、Xbox、DualShock、8BitDo，手上的手把都能用。</em>
</p>

<p align="center">
  <a href="https://github.com/belgatitamiau/kairopad-wifi/releases"><img src="../.github/assets/badges/release.svg" alt="版本 1.3.1"></a>
  <img src="../.github/assets/badges/android.svg" alt="Android 7.0+">
  <img src="../.github/assets/badges/linux.svg" alt="Linux (uinput)">
  <img src="../.github/assets/badges/python.svg" alt="Python 3.11+">
  <img src="../.github/assets/badges/players.svg" alt="最多 4 名玩家">
  <img src="../.github/assets/badges/rumble.svg" alt="支援振動">
  <a href="LICENSE"><img src="../.github/assets/badges/license.svg" alt="MIT 授權條款"></a>
</p>

<div align="center">
  <img src="../.github/assets/dashboard.png" alt="連接了兩名玩家的 KairoPad 面板">
</div>

## 什麼是 KairoPad？

KairoPad 把你已有的手把變成 PC 上**真正的 Xbox 360 手把**。手機透過 Wi-Fi 把輸入傳送給一個小型 Python 伺服器，伺服器再透過 Linux 的 `uinput` 注入輸入——Steam 以及任何遊戲或模擬器都能原生辨識，不需安裝驅動程式，也不需要 root。

專為沙發遊戲設計：夾在手機上的伸縮手把，或手機能辨識的任何藍牙 / USB-OTG 手把。

## 螢幕截圖

<table>
  <tr>
    <td width="50%"><img src="../.github/assets/phone-connect.png" alt="帶 QR 碼配對的連線畫面"></td>
    <td width="50%"><img src="../.github/assets/phone-player.png" alt="帶電量條的玩家畫面"></td>
  </tr>
  <tr>
    <td><img src="../.github/assets/phone-options.png" alt="帶面板與開關的選項頁面"></td>
    <td><img src="../.github/assets/phone-color.png" alt="自訂取色器"></td>
  </tr>
</table>

## 功能

**遊玩**
- 最多支援 **4 名玩家**，每人一台手機，每台手機都有獨立的虛擬手把。
- 相容**手機支援的任何手把**：藍牙、USB-OTG 或伸縮式（已用 GameSir X5 Lite 測試）。
- 遊戲看到的是透過 `uinput` 建立的**真正的 Xbox 360 手把**：Steam Input、XInput 遊戲、模擬器，全都適用。
- Wi-Fi 短暫中斷後**自動重新連線**（最多三次，間隔遞增），並保留你的玩家編號。

**手感**
- **力回饋**：遊戲中的振動依真實振幅與時長轉發到手機的馬達。
- **低延遲**：TCP_NODELAY，最高約 120 Hz 回報，在區域網路上幾乎察覺不到。

**個人化**
- 五種面板加上一個**自訂取色器**，整套配色由你選擇的色相產生。
- 面板顏色的**電量條**，螢幕關閉時依然可見。
- **螢幕關閉模式**：連點兩下讓螢幕全黑，同時保持輸入。
- 電量與振動開關，跨啟動保存。

**面板**
- 每位玩家的即時檢視：搖桿、方向鍵、按鈕、扳機與振動指示。
- 每位玩家的回報頻率與虛擬裝置節點（`/dev/input/eventXX`）。
- 連線與中斷事件記錄、QR 配對、可複製的位址。

## 支援的手把

只要 Android 手機能辨識，就能用——讀取輸入的是手機：

| 手把 | 連線方式 | 狀態 |
|---|---|---|
| GameSir X5 Lite | USB-C | 已測試 |
| Xbox / Xbox Elite | 藍牙 | 預期可用 |
| DualShock 4 / DualSense | 藍牙 | 預期可用 |
| 8BitDo | 藍牙 | 預期可用 |
| Switch Pro | 藍牙 | 預期可用 |

## 快速開始

1. **手機** —— 從 [Releases](https://github.com/belgatitamiau/kairopad-wifi/releases) 下載 APK 並安裝。
2. **PC** —— 從同一個版本下載原始碼壓縮檔，解壓縮後執行伺服器：

   ```bash
   bash server/start.sh
   ```

   （或連點 `KairoPad.desktop`）。首次執行會自動安裝 Python 相依套件並開啟面板。
3. **配對** —— 在手機上開啟應用程式，掃描面板上的 QR 碼，把手把連到手機，開始遊戲。

## 系統需求

**PC**：Linux 與 Python 3.11 或更新版本。`evdev` 會在首次執行時編譯，因此可能需要編譯器與 Python 標頭檔（Fedora 上是 `gcc` + `python3-devel`，Debian/Ubuntu 上是 `build-essential` + `python3-dev`）。

寫入 `/dev/uinput` 需要一次性加入 udev 規則：

```bash
echo 'KERNEL=="uinput", MODE="0666"' | sudo tee /etc/udev/rules.d/99-uinput.rules
sudo udevadm control --reload-rules && sudo udevadm trigger
```

**手機**：Android 7.0 或更新版本。遊戲時請讓應用程式保持在前景：Android 不會把手把輸入交給背景應用程式，螢幕關閉模式就是為了在畫面全黑時讓它保持運作。

**連接埠**：`60001/tcp` 用於手把資料，`8080/tcp` 用於面板（若被佔用會自動改用空閒連接埠）。

## 運作原理

```mermaid
flowchart LR
    C[手把] --> P[Android 應用程式]
    P -- "20 位元組封包 · TCP 60001" --> S[Python 伺服器]
    S -- uinput --> V[虛擬 Xbox 360 手把]
    V --> G[遊戲 / Steam]
    G -- 力回饋 --> V
    V -- "EV_FF 播放" --> S
    S -- "「V」訊息" --> P
    P --> H[手機振動]
    S -- "即時狀態 · HTTP" --> D[Web 面板]
```

應用程式擷取手把事件，把完整狀態打包成固定的 20 位元組封包，每秒傳送約 60 次。伺服器透過 `uinput` 把每個封包寫入虛擬 Xbox 360 裝置。反向通道傳送振動命令，而一個 keepalive 位元組讓手機能發現 PC 已經消失，而不是以為還連著。

## 開發

```bash
# 伺服器
server/.venv/bin/python -m pytest server/tests     # 封包格式
server/.venv/bin/python server/tools/fftest.py     # 測試 0 號手把的振動

# android
cd android && ./gradlew testDebugUnitTest           # 封包格式
cd android && ./gradlew assembleDebug
```

### 面板開發模式

設計面板時，能直接指出元素會方便得多：

```bash
pnpm dev      # http://127.0.0.1:8090，筆記層 + 自動重新載入
pnpm notes    # 在終端列出筆記
```

按 **Anotar**（或 `Alt+N`），點擊任意元素並寫下要改什麼。筆記存放在 `notes/dashboard-notes.json`，不進 git。

需要 JDK 17（Gradle 8.11.1 不支援 Java 25 及以上）與 Android SDK 34。

## 常見問題

**能在 PC 上用我的 GameSir 手把嗎？**
可以：把它連到手機，開啟 KairoPad，掃描面板上的 QR 碼。PC 會把它辨識成普通的 Xbox 360 手把。

**支援 Steam 嗎？**
支援。它顯示為 Xbox 360 控制器，Steam Input、大螢幕模式與任何遊戲都會把它當作有線手把。

**需要 root 嗎？**
不需要。伺服器以一般使用者執行，只有一次性設定 `/dev/uinput` 的 udev 規則需要 sudo。

**為什麼手機必須保持亮屏？**
Android 只把手把輸入交給處於焦點的應用程式。螢幕關閉模式會在把畫面塗黑的同時讓應用程式保持焦點。

**可以用多台手機嗎？**
可以，最多四台，每台作為獨立玩家。

**Windows 呢？**
計畫透過 `vgamepad` / ViGEmBus 支援；目前版本以 Linux 為主。

## 隱私

所有資料都留在本機網路。應用程式與伺服器不與任何外部服務通訊，沒有遙測，面板也不會從網際網路載入任何內容。

## 致謝

- **Press Start 2P** 字型，作者 CodeMan38，SIL Open Font License。
- 連線音效來自免費的 *retro sounds FX* 音效包。
- 本儲存庫中的其他內容均為原創。

## 授權條款

程式碼採用 [MIT](../LICENSE)。隨附資源（字型、音效）保留各自的授權條款。
