<p align="right">
  <a href="../README.md">EN</a> | <a href="./README.es.md">ES</a> | <strong>PT</strong> | <a href="./README.ja.md">JA</a> | <a href="./README.zh-CN.md">简</a> | <a href="./README.zh-TW.md">繁</a> | <a href="./README.ru.md">RU</a> | <a href="./README.ko.md">KO</a>
</p>

<div align="center">
  <img src="../.github/assets/logo.png" alt="KairoPad" width="120">
  <h1>KairoPad</h1>
</div>

<p align="center">
  <em>Use seu celular Android como um gamepad Xbox 360 sem fio para o PC — conecte qualquer controle: GameSir, Xbox, DualShock ou 8BitDo.</em>
</p>

<p align="center">
  <a href="https://github.com/belgatitamiau/kairopad-wifi/releases"><img src="../.github/assets/badges/release.svg" alt="Versão 1.3.1"></a>
  <img src="../.github/assets/badges/android.svg" alt="Android 7.0+">
  <img src="../.github/assets/badges/linux.svg" alt="Linux (uinput)">
  <img src="../.github/assets/badges/python.svg" alt="Python 3.11+">
  <img src="../.github/assets/badges/players.svg" alt="Até 4 jogadores">
  <img src="../.github/assets/badges/rumble.svg" alt="Suporte a vibração">
  <a href="LICENSE"><img src="../.github/assets/badges/license.svg" alt="Licença MIT"></a>
</p>

<div align="center">
  <img src="../.github/assets/dashboard.png" alt="Painel do KairoPad com dois jogadores conectados">
</div>

## O que é o KairoPad?

O KairoPad transforma o controle que você já tem em um **gamepad Xbox 360 real** no seu PC. O celular envia a entrada por Wi-Fi para um pequeno servidor em Python, que a injeta pelo `uinput` do Linux — então o Steam e qualquer outro jogo ou emulador a reconhecem nativamente, sem instalar drivers e sem root.

Feito para jogar do sofá: um controle telescópico acoplado ao celular, ou qualquer controle Bluetooth / USB-OTG que o celular reconheça.

## Capturas

<table>
  <tr>
    <td width="50%"><img src="../.github/assets/phone-connect.png" alt="Tela de conexão com pareamento por QR"></td>
    <td width="50%"><img src="../.github/assets/phone-player.png" alt="Tela do jogador com a barra de bateria"></td>
  </tr>
  <tr>
    <td><img src="../.github/assets/phone-options.png" alt="Painel de opções com skins e chaves"></td>
    <td><img src="../.github/assets/phone-color.png" alt="Seletor de cor personalizado"></td>
  </tr>
</table>

## Recursos

**Jogar**
- Até **4 jogadores**, um celular cada; cada celular recebe seu próprio controle virtual.
- Funciona com **qualquer controle que o celular suporte**: Bluetooth, USB-OTG ou telescópico (testado com um GameSir X5 Lite).
- Os jogos veem um **gamepad Xbox 360 real** pelo `uinput`: Steam Input, jogos XInput, emuladores, o que for.
- **Reconecta sozinho** depois de uma falha de Wi-Fi (três tentativas com espera crescente) e mantém o seu número de jogador.

**Sensação**
- **Force feedback**: a vibração do jogo é enviada ao motor do celular com a amplitude e a duração reais.
- **Baixa latência**: TCP_NODELAY, até ~120 Hz de relatórios, imperceptível em rede local.

**Do seu jeito**
- Cinco skins mais um **seletor de cor personalizado**; toda a paleta é derivada do tom escolhido.
- **Barra de bateria** na cor da skin, visível mesmo com a tela apagada.
- **Modo tela apagada**: toque duplo para deixar a tela preta mantendo a entrada ativa.
- Chaves de bateria e vibração, salvas entre sessões.

**Painel**
- Visão ao vivo por jogador: analógicos, direcional, botões, gatilhos e indicador de vibração.
- Taxa de relatórios e nó do dispositivo virtual (`/dev/input/eventXX`) de cada jogador.
- Registro de eventos de conexão e desconexão, pareamento por QR e endereço copiável.

## Controles compatíveis

Qualquer controle que o seu celular Android consiga ver funciona, porque é o celular que lê:

| Controle | Conexão | Status |
|---|---|---|
| GameSir X5 Lite | USB-C | testado |
| Xbox / Xbox Elite | Bluetooth | esperado |
| DualShock 4 / DualSense | Bluetooth | esperado |
| 8BitDo | Bluetooth | esperado |
| Switch Pro | Bluetooth | esperado |

## Início rápido

1. **Celular** — baixe o APK em [Releases](https://github.com/belgatitamiau/kairopad-wifi/releases) e instale.
2. **PC** — baixe o zip do código-fonte no mesmo release, extraia e execute o servidor:

   ```bash
   bash server/start.sh
   ```

   (ou dê dois cliques em `KairoPad.desktop`). A primeira execução instala as dependências de Python e abre o painel.
3. **Parear** — abra o app no celular, escaneie o QR do painel, conecte o controle ao celular e jogue.

## Requisitos

**PC**: Linux e Python 3.11 ou superior. O `evdev` é compilado na primeira execução, então você pode precisar de um compilador e dos headers do Python (`gcc` + `python3-devel` no Fedora, `build-essential` + `python3-dev` no Debian/Ubuntu).

Escrever em `/dev/uinput` exige uma regra udev, uma única vez:

```bash
echo 'KERNEL=="uinput", MODE="0666"' | sudo tee /etc/udev/rules.d/99-uinput.rules
sudo udevadm control --reload-rules && sudo udevadm trigger
```

**Celular**: Android 7.0 ou superior. Mantenha o app em primeiro plano enquanto joga: o Android não entrega entrada de gamepad a apps em segundo plano, e o modo tela apagada existe para mantê-lo acordado com a tela preta.

**Portas**: `60001/tcp` para os dados do gamepad, `8080/tcp` para o painel (se ocupada, usa uma porta livre).

## Como funciona

```mermaid
flowchart LR
    C[Controle] --> P[App Android]
    P -- "relatórios de 20 bytes · TCP 60001" --> S[Servidor Python]
    S -- uinput --> V[Gamepad Xbox 360 virtual]
    V --> G[Jogo / Steam]
    G -- force feedback --> V
    V -- "reprodução EV_FF" --> S
    S -- "mensagens 'V'" --> P
    P --> H[Vibração do celular]
    S -- "estado ao vivo · HTTP" --> D[Painel web]
```

O app captura os eventos do controle, empacota o estado completo em um relatório fixo de 20 bytes e envia cerca de 60 por segundo. O servidor escreve cada relatório em um dispositivo Xbox 360 virtual pelo `uinput`. O caminho inverso leva os comandos de vibração, e um byte de keepalive permite que o celular perceba que o PC sumiu em vez de achar que continua conectado.

## Desenvolvimento

```bash
# servidor
server/.venv/bin/python -m pytest server/tests     # formato do pacote
server/.venv/bin/python server/tools/fftest.py     # pulsa a vibração do pad 0

# android
cd android && ./gradlew testDebugUnitTest           # formato do pacote
cd android && ./gradlew assembleDebug
```

### Modo dev do painel

Desenhar o painel fica mais fácil quando você pode apontar as coisas:

```bash
pnpm dev      # http://127.0.0.1:8090, camada de notas + recarga automática
pnpm notes    # lista as notas no terminal
```

Clique em **Anotar** (ou `Alt+N`), toque em qualquer elemento e escreva o que deve mudar. As notas vão para `notes/dashboard-notes.json` e ficam fora do git.

Requer JDK 17 (o Gradle 8.11.1 não roda em Java 25+) e Android SDK 34.

## Perguntas frequentes

**Posso usar meu controle GameSir no PC?**
Sim: conecte-o ao celular, abra o KairoPad e escaneie o QR do painel. O PC o recebe como um gamepad Xbox 360 normal.

**Funciona com o Steam?**
Sim. Ele aparece como um controle Xbox 360, então o Steam Input, o Big Picture e qualquer jogo o tratam como um gamepad com cabo.

**Preciso de root?**
Não. O servidor roda com o seu usuário; só a regra udev de `/dev/uinput` precisa de sudo, uma vez.

**Por que o celular precisa ficar ligado?**
O Android só entrega entrada de gamepad ao app em foco. O modo tela apagada o mantém em foco enquanto pinta a tela de preto.

**Posso usar mais de um celular?**
Sim, até quatro, cada um como um jogador separado.

**Windows?**
Planejado via `vgamepad` / ViGEmBus; o release atual é para Linux.

## Privacidade

Tudo fica na sua rede local. O app e o servidor não falam com nenhum serviço externo, não há telemetria e o painel não carrega nada da internet.

## Créditos

- Fonte **Press Start 2P** de CodeMan38, SIL Open Font License.
- Efeitos sonoros de conexão de um pacote gratuito *retro sounds FX*.
- Todo o resto neste repositório é trabalho original.

## Licença

[MIT](../LICENSE) para o código. Os recursos incluídos (fonte, efeitos sonoros) mantêm suas próprias licenças.
