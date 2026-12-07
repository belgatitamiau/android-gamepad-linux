<p align="right">
  <a href="../README.md">EN</a> | <a href="./README.es.md">ES</a> | <a href="./README.pt-BR.md">PT</a> | <strong>JA</strong> | <a href="./README.zh-CN.md">简</a> | <a href="./README.zh-TW.md">繁</a> | <a href="./README.ru.md">RU</a> | <a href="./README.ko.md">KO</a>
</p>

<div align="center">
  <img src="../.github/assets/logo.png" alt="KairoPad" width="120">
  <h1>KairoPad</h1>
</div>

<p align="center">
  <em>Android スマホを PC 用のワイヤレス Xbox 360 ゲームパッドに。GameSir、Xbox、DualShock、8BitDo など、お手持ちのコントローラーをそのまま使えます。</em>
</p>

<p align="center">
  <a href="https://github.com/belgatitamiau/kairopad-wifi/releases"><img src="../.github/assets/badges/release.svg" alt="リリース 1.3.1"></a>
  <img src="../.github/assets/badges/android.svg" alt="Android 7.0 以上">
  <img src="../.github/assets/badges/linux.svg" alt="Linux (uinput)">
  <img src="../.github/assets/badges/python.svg" alt="Python 3.11 以上">
  <img src="../.github/assets/badges/players.svg" alt="最大 4 人">
  <img src="../.github/assets/badges/rumble.svg" alt="振動対応">
  <a href="LICENSE"><img src="../.github/assets/badges/license.svg" alt="MIT ライセンス"></a>
</p>

<div align="center">
  <img src="../.github/assets/dashboard.png" alt="2 人のプレイヤーが接続された KairoPad のダッシュボード">
</div>

## KairoPad とは？

KairoPad は、お手持ちのコントローラーを PC 上で**本物の Xbox 360 ゲームパッド**に変えます。スマホが Wi-Fi 経由で入力を小さな Python サーバーへ送り、サーバーが Linux の `uinput` を通して入力します。Steam をはじめ、あらゆるゲームやエミュレーターがドライバーのインストールも root もなしにネイティブに認識します。

ソファでのプレイ向けに作られています。スマホに挟むタイプのコントローラーでも、スマホが認識する Bluetooth / USB-OTG のパッドでも構いません。

## スクリーンショット

<table>
  <tr>
    <td width="50%"><img src="../.github/assets/phone-connect.png" alt="QR でペアリングする接続画面"></td>
    <td width="50%"><img src="../.github/assets/phone-player.png" alt="バッテリーバー付きのプレイヤー画面"></td>
  </tr>
  <tr>
    <td><img src="../.github/assets/phone-options.png" alt="スキンとスイッチがある設定パネル"></td>
    <td><img src="../.github/assets/phone-color.png" alt="カスタムカラーピッカー"></td>
  </tr>
</table>

## 機能

**プレイ**
- **最大 4 人**まで、1 人につきスマホ 1 台。スマホごとに専用の仮想コントローラーが割り当てられます。
- **スマホが認識するコントローラーなら何でも**使えます：Bluetooth、USB-OTG、挟み込みタイプ（GameSir X5 Lite で動作確認済み）。
- ゲームからは `uinput` 経由の**本物の Xbox 360 パッド**として見えます：Steam Input、XInput 対応ゲーム、エミュレーターなど何でも。
- Wi-Fi が途切れても**自動で再接続**し（最大 3 回、間隔を広げながら）、プレイヤー番号を保ちます。

**操作感**
- **フォースフィードバック**：ゲームの振動を、実際の振幅と長さでスマホのバイブレーションに伝えます。
- **低遅延**：TCP_NODELAY、最大約 120 Hz のレポート。ローカルネットワークでは気づかないレベルです。

**カスタマイズ**
- 5 種類のスキンと**カスタムカラーピッカー**。パレット全体が選んだ色相から生成されます。
- スキンの色に合わせた**バッテリーバー**。画面オフ中でも表示されます。
- **画面オフモード**：ダブルタップで画面を黒くしながら入力を維持します。
- バッテリーと振動のスイッチは、起動をまたいで保存されます。

**ダッシュボード**
- プレイヤーごとのライブ表示：スティック、十字キー、ボタン、トリガー、振動インジケーター。
- 各プレイヤーのレポートレートと仮想デバイスのノード（`/dev/input/eventXX`）。
- 接続・切断のイベントログ、QR ペアリング、コピーできるアドレス。

## 対応コントローラー

読み取りはスマホ側が行うため、Android スマホが認識できるコントローラーなら何でも動きます：

| コントローラー | 接続 | 状態 |
|---|---|---|
| GameSir X5 Lite | USB-C | 動作確認済み |
| Xbox / Xbox Elite | Bluetooth | 対応想定 |
| DualShock 4 / DualSense | Bluetooth | 対応想定 |
| 8BitDo | Bluetooth | 対応想定 |
| Switch Pro | Bluetooth | 対応想定 |

## クイックスタート

1. **スマホ** — [Releases](https://github.com/belgatitamiau/kairopad-wifi/releases) から APK をダウンロードしてインストールします。
2. **PC** — 同じリリースのソース zip をダウンロードして展開し、サーバーを実行します：

   ```bash
   bash server/start.sh
   ```

   （または `KairoPad.desktop` をダブルクリック）。初回実行時に Python の依存関係をインストールし、ダッシュボードを開きます。
3. **ペアリング** — スマホでアプリを開き、ダッシュボードの QR をスキャンし、コントローラーをスマホにつないでプレイします。

## 必要環境

**PC**: Linux と Python 3.11 以上。`evdev` は初回実行時にビルドされるため、コンパイラーと Python のヘッダーが必要になる場合があります（Fedora では `gcc` + `python3-devel`、Debian/Ubuntu では `build-essential` + `python3-dev`）。

`/dev/uinput` への書き込みには、一度だけ udev ルールが必要です：

```bash
echo 'KERNEL=="uinput", MODE="0666"' | sudo tee /etc/udev/rules.d/99-uinput.rules
sudo udevadm control --reload-rules && sudo udevadm trigger
```

**スマホ**: Android 7.0 以上。プレイ中はアプリを前面に保ってください。Android はバックグラウンドのアプリにゲームパッド入力を渡さないため、画面を黒くしたまま起動状態を保つ画面オフモードがあります。

**ポート**: ゲームパッドのデータに `60001/tcp`、ダッシュボードに `8080/tcp`（使用中なら空いているポートを使います）。

## 仕組み

```mermaid
flowchart LR
    C[コントローラー] --> P[Android アプリ]
    P -- "20 バイトのレポート · TCP 60001" --> S[Python サーバー]
    S -- uinput --> V[仮想 Xbox 360 パッド]
    V --> G[ゲーム / Steam]
    G -- フォースフィードバック --> V
    V -- "EV_FF の再生" --> S
    S -- "「V」メッセージ" --> P
    P --> H[スマホの振動]
    S -- "ライブ状態 · HTTP" --> D[Web ダッシュボード]
```

アプリはコントローラーのイベントを取得し、パッド全体の状態を固定 20 バイトのレポートにまとめて毎秒約 60 回送ります。サーバーは各レポートを `uinput` 経由で仮想 Xbox 360 デバイスに書き込みます。逆方向の経路は振動コマンドを運び、keepalive バイトによってスマホは「まだ接続しているつもり」ではなく PC が消えたことを検知できます。

## 開発

```bash
# サーバー
server/.venv/bin/python -m pytest server/tests     # ワイヤーフォーマット
server/.venv/bin/python server/tools/fftest.py     # パッド 0 の振動をテスト

# android
cd android && ./gradlew testDebugUnitTest           # ワイヤーフォーマット
cd android && ./gradlew assembleDebug
```

### ダッシュボードの開発モード

ダッシュボードは、指差して伝えられると作りやすい:

```bash
pnpm dev      # http://127.0.0.1:8090、ノート用オーバーレイ + 自動リロード
pnpm notes    # ターミナルでノートを一覧
```

**Anotar**（または `Alt+N`）を押し、要素をクリックして変えたいことを書きます。ノートは `notes/dashboard-notes.json` に保存され、git には入りません。

JDK 17（Gradle 8.11.1 は Java 25 以上では動作しません）と Android SDK 34 が必要です。

## よくある質問

**GameSir のコントローラーを PC で使えますか？**
はい。スマホにつないで KairoPad を開き、ダッシュボードの QR をスキャンしてください。PC 側では通常の Xbox 360 パッドとして認識されます。

**Steam で動きますか？**
はい。Xbox 360 コントローラーとして表示されるため、Steam Input、Big Picture、あらゆるゲームが有線パッドと同じように扱います。

**root は必要ですか？**
いいえ。サーバーは通常のユーザーで動作します。sudo が必要なのは `/dev/uinput` の udev ルールを一度設定するときだけです。

**なぜスマホの画面をつけたままにするのですか？**
Android はフォーカス中のアプリにしかゲームパッド入力を渡しません。画面オフモードは、画面を黒く塗りながらアプリのフォーカスを保ちます。

**スマホを複数使えますか？**
はい、最大 4 台まで、それぞれ別のプレイヤーとして使えます。

**Windows は？**
`vgamepad` / ViGEmBus での対応を予定しています。現在のリリースは Linux 向けです。

## プライバシー

すべてローカルネットワーク内で完結します。アプリとサーバーは外部サービスと通信せず、テレメトリーもなく、ダッシュボードはインターネットから何も読み込みません。

## クレジット

- **Press Start 2P** フォント by CodeMan38、SIL Open Font License。
- 接続時の効果音は無料の *retro sounds FX* パックより。
- それ以外はすべてこのリポジトリのオリジナルです。

## ライセンス

コードは [MIT](../LICENSE)。同梱の素材（フォント、効果音）はそれぞれのライセンスに従います。
