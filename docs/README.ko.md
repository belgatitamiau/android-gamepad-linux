<p align="right">
  <a href="../README.md">EN</a> | <a href="./README.es.md">ES</a> | <a href="./README.pt-BR.md">PT</a> | <a href="./README.ja.md">JA</a> | <a href="./README.zh-CN.md">简</a> | <a href="./README.zh-TW.md">繁</a> | <a href="./README.ru.md">RU</a> | <strong>KO</strong>
</p>

<div align="center">
  <img src="../.github/assets/logo.png" alt="KairoPad" width="120">
  <h1>KairoPad</h1>
</div>

<p align="center">
  <em>안드로이드 폰을 PC용 무선 Xbox 360 게임패드로 — GameSir, Xbox, DualShock, 8BitDo 등 가지고 있는 컨트롤러를 그대로 쓰세요.</em>
</p>

<p align="center">
  <a href="https://github.com/belgatitamiau/kairopad-wifi/releases"><img src="../.github/assets/badges/release.svg" alt="릴리스 1.3.1"></a>
  <img src="../.github/assets/badges/android.svg" alt="Android 7.0+">
  <img src="../.github/assets/badges/linux.svg" alt="Linux (uinput)">
  <img src="../.github/assets/badges/python.svg" alt="Python 3.11+">
  <img src="../.github/assets/badges/players.svg" alt="최대 4명">
  <img src="../.github/assets/badges/rumble.svg" alt="진동 지원">
  <a href="LICENSE"><img src="../.github/assets/badges/license.svg" alt="MIT 라이선스"></a>
</p>

<div align="center">
  <img src="../.github/assets/dashboard.png" alt="두 명의 플레이어가 연결된 KairoPad 대시보드">
</div>

## KairoPad란?

KairoPad는 가지고 있는 컨트롤러를 PC에서 **진짜 Xbox 360 게임패드**로 만들어 줍니다. 폰이 Wi-Fi로 입력을 작은 Python 서버에 보내고, 서버가 Linux `uinput`을 통해 입력을 주입합니다. 그래서 Steam을 비롯한 모든 게임과 에뮬레이터가 드라이버 설치나 root 없이 기본으로 인식합니다.

소파에서 즐기는 플레이를 위해 만들었습니다. 폰에 끼우는 텔레스코픽 컨트롤러든, 폰이 인식하는 아무 블루투스 / USB-OTG 패드든 좋습니다.

## 스크린샷

<table>
  <tr>
    <td width="50%"><img src="../.github/assets/phone-connect.png" alt="QR 페어링이 있는 연결 화면"></td>
    <td width="50%"><img src="../.github/assets/phone-player.png" alt="배터리 바가 있는 플레이어 화면"></td>
  </tr>
  <tr>
    <td><img src="../.github/assets/phone-options.png" alt="스킨과 스위치가 있는 옵션 패널"></td>
    <td><img src="../.github/assets/phone-color.png" alt="사용자 지정 색상 선택기"></td>
  </tr>
</table>

## 기능

**플레이**
- **최대 4명**까지, 한 명당 폰 한 대. 폰마다 전용 가상 컨트롤러가 배정됩니다.
- **폰이 지원하는 모든 컨트롤러**로 동작합니다: 블루투스, USB-OTG, 텔레스코픽(GameSir X5 Lite로 테스트 완료).
- 게임에서는 `uinput`을 통한 **진짜 Xbox 360 패드**로 보입니다: Steam Input, XInput 게임, 에뮬레이터 등 무엇이든.
- Wi-Fi가 끊겨도 **자동으로 다시 연결**하고(최대 3회, 간격을 늘려가며) 플레이어 번호를 유지합니다.

**손맛**
- **포스 피드백**: 게임의 진동을 실제 진폭과 길이로 폰의 진동 모터에 전달합니다.
- **낮은 지연**: TCP_NODELAY, 최대 약 120 Hz 리포트, 로컬 네트워크에서는 느끼기 어렵습니다.

**나만의 설정**
- 다섯 가지 스킨과 **사용자 지정 색상 선택기**. 선택한 색상에서 전체 팔레트가 만들어집니다.
- 스킨 색상의 **배터리 바**, 화면이 꺼진 상태에서도 보입니다.
- **화면 꺼짐 모드**: 두 번 탭하면 화면이 검게 변하면서 입력은 계속됩니다.
- 배터리와 진동 스위치는 실행 간에 저장됩니다.

**대시보드**
- 플레이어별 실시간 보기: 스틱, 방향 패드, 버튼, 트리거, 진동 표시.
- 플레이어별 리포트 빈도와 가상 장치 노드(`/dev/input/eventXX`).
- 연결/해제 이벤트 로그, QR 페어링, 복사 가능한 주소.

## 지원 컨트롤러

입력을 읽는 쪽이 폰이므로, 안드로이드 폰이 인식하는 컨트롤러라면 무엇이든 동작합니다:

| 컨트롤러 | 연결 | 상태 |
|---|---|---|
| GameSir X5 Lite | USB-C | 테스트 완료 |
| Xbox / Xbox Elite | 블루투스 | 예상 |
| DualShock 4 / DualSense | 블루투스 | 예상 |
| 8BitDo | 블루투스 | 예상 |
| Switch Pro | 블루투스 | 예상 |

## 빠른 시작

1. **폰** — [Releases](https://github.com/belgatitamiau/kairopad-wifi/releases)에서 APK를 내려받아 설치합니다.
2. **PC** — 같은 릴리스에서 소스 zip을 내려받아 압축을 풀고 서버를 실행합니다:

   ```bash
   bash server/start.sh
   ```

   (또는 `KairoPad.desktop`을 두 번 클릭). 처음 실행하면 Python 의존성을 설치하고 대시보드를 엽니다.
3. **페어링** — 폰에서 앱을 열고 대시보드의 QR을 스캔한 뒤, 컨트롤러를 폰에 연결하고 플레이합니다.

## 요구 사항

**PC**: Linux와 Python 3.11 이상. `evdev`는 처음 실행할 때 빌드되므로 컴파일러와 Python 헤더가 필요할 수 있습니다(Fedora는 `gcc` + `python3-devel`, Debian/Ubuntu는 `build-essential` + `python3-dev`).

`/dev/uinput`에 쓰려면 udev 규칙을 한 번 추가해야 합니다:

```bash
echo 'KERNEL=="uinput", MODE="0666"' | sudo tee /etc/udev/rules.d/99-uinput.rules
sudo udevadm control --reload-rules && sudo udevadm trigger
```

**폰**: Android 7.0 이상. 플레이하는 동안 앱을 전면에 유지하세요. 안드로이드는 백그라운드 앱에 게임패드 입력을 전달하지 않으며, 화면 꺼짐 모드는 화면을 검게 한 채 앱을 활성 상태로 유지합니다.

**포트**: 게임패드 데이터는 `60001/tcp`, 대시보드는 `8080/tcp`(사용 중이면 빈 포트를 사용합니다).

## 작동 방식

```mermaid
flowchart LR
    C[컨트롤러] --> P[안드로이드 앱]
    P -- "20바이트 리포트 · TCP 60001" --> S[Python 서버]
    S -- uinput --> V[가상 Xbox 360 패드]
    V --> G[게임 / Steam]
    G -- 포스 피드백 --> V
    V -- "EV_FF 재생" --> S
    S -- "'V' 메시지" --> P
    P --> H[폰 진동]
    S -- "실시간 상태 · HTTP" --> D[웹 대시보드]
```

앱은 컨트롤러 이벤트를 잡아 패드의 전체 상태를 고정 20바이트 리포트로 묶어 초당 약 60회 보냅니다. 서버는 각 리포트를 `uinput`을 통해 가상 Xbox 360 장치에 씁니다. 반대 방향 경로는 진동 명령을 실어 나르고, keepalive 바이트 덕분에 폰은 PC가 사라진 것을 알아채고 계속 연결된 척하지 않습니다.

## 개발

```bash
# 서버
server/.venv/bin/python -m pytest server/tests     # 리포트 형식
server/.venv/bin/python server/tools/fftest.py     # 0번 패드 진동 테스트

# android
cd android && ./gradlew testDebugUnitTest           # 리포트 형식
cd android && ./gradlew assembleDebug
```

### 대시보드 개발 모드

대시보드는 요소를 직접 가리키며 만들면 훨씬 편합니다:

```bash
pnpm dev      # http://127.0.0.1:8090, 노트 오버레이 + 자동 새로고침
pnpm notes    # 터미널에서 노트 목록 보기
```

**Anotar**(또는 `Alt+N`)를 누르고 요소를 클릭해 바꿀 내용을 적으세요. 노트는 `notes/dashboard-notes.json`에 저장되고 git에는 들어가지 않습니다.

JDK 17(Gradle 8.11.1은 Java 25 이상에서 동작하지 않습니다)과 Android SDK 34가 필요합니다.

## 자주 묻는 질문

**GameSir 컨트롤러를 PC에서 쓸 수 있나요?**
네. 폰에 연결하고 KairoPad를 열어 대시보드의 QR을 스캔하세요. PC는 이를 일반 Xbox 360 패드로 인식합니다.

**Steam에서 동작하나요?**
네. Xbox 360 컨트롤러로 표시되므로 Steam Input, Big Picture, 모든 게임이 유선 패드처럼 다룹니다.

**root가 필요한가요?**
아니요. 서버는 일반 사용자로 실행되며, sudo는 `/dev/uinput` udev 규칙을 한 번 설정할 때만 필요합니다.

**왜 폰 화면을 켜 둬야 하나요?**
안드로이드는 포커스된 앱에만 게임패드 입력을 전달합니다. 화면 꺼짐 모드는 화면을 검게 칠하면서 앱의 포커스를 유지합니다.

**폰을 여러 대 쓸 수 있나요?**
네, 최대 4대까지 각각 별도 플레이어로 사용할 수 있습니다.

**Windows는요?**
`vgamepad` / ViGEmBus를 통한 지원을 계획 중입니다. 현재 릴리스는 Linux 대상입니다.

## 개인정보

모든 것이 로컬 네트워크 안에 머뭅니다. 앱과 서버는 외부 서비스와 통신하지 않고, 텔레메트리가 없으며, 대시보드는 인터넷에서 아무것도 불러오지 않습니다.

## 크레딧

- **Press Start 2P** 폰트 by CodeMan38, SIL Open Font License.
- 연결 효과음은 무료 *retro sounds FX* 팩에서 가져왔습니다.
- 이 저장소의 나머지는 모두 자체 제작입니다.

## 라이선스

코드는 [MIT](../LICENSE). 포함된 리소스(폰트, 효과음)는 각자의 라이선스를 따릅니다.
