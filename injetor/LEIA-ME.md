# Los Pitufos em uma DLL

`pitufos.dll`, em `injetor/dist`, leva o mod inteiro: classes Java, imagens, sons, shaders e a biblioteca em Rust. Uma DLL só serve para três versões (x64) e escolhe sozinha a do jogo aberto:

| Versão | Onde funciona |
|---|---|
| 26.2 | Fabric com outros mods, como no OneClient, e vanilla |
| 1.21.11 | Fabric |
| 1.8.9 | Fabric (Ornithe), como no OneClient; no Forge não |

Em outra versão nada é trocado no jogo: o injetor ou uma janela diz qual é a versão aberta. Cada versão nova precisa do código do mod portado para ela. O `.jar` do Los Pitufos não pode estar na pasta `mods`.

## Injetar

1. Abra o Minecraft em uma dessas versões, por exemplo pelo OneClient. Injete com a janela já aberta: enquanto ele carrega, na tela inicial ou dentro de um mundo.
2. Injete. Não precisa de PID nem de abrir a pasta: o injetor acha a janela do Minecraft, mostra a versão e ignora as que a DLL não tem.

   ```powershell
   & "C:\dir client\injetor\dist\injector.exe"
   ```

   Antes, ele baixa sozinho a DLL mais nova da release `dll` (pelo Worker, `cloudflare/download.js`); ninguém precisa compilar. Sem internet ele usa a DLL que já está na pasta. Uma DLL compilada aqui (`compilar.bat` escreve `local` em `pitufos.dll.version`) não é trocada.

   Com um jogo aberto ele injeta e fecha. Com dois ou mais, mostra uma lista numerada, pergunta em qual injetar e continua aberto para os outros (Enter fecha). No Linux (inclusive pelo Wine) use o `pitufos-linux`, que também se atualiza sozinho.

3. Um morcego com uma barra cobre a tela enquanto o client carrega e some quando ela chega a 100%. Depois, Shift direito abre o menu dentro de um mundo.

Se o Shift direito abrir o OneConfig no lugar do menu, os dois estão na mesma tecla: apague ou troque a tecla do OneConfig nas opções dele, ou troque a do Los Pitufos em Controles.

O [minecraft-injector](https://github.com/onetruetater/minecraft-injector) recebe primeiro a DLL e depois o PID (`Get-Process javaw | Select-Object Id, MainWindowTitle`). Passe sempre o PID nele: sem ele, o programa pega a primeira janela com "Minecraft" no título, que pode ser outro jogo ou uma aba do navegador.

A DLL vale até o jogo fechar; na próxima vez, injete de novo. As configs ficam em `config/pitufosclient/` na pasta do jogo, iguais às do mod (com o Discord vinculado, em `.pitufosclient/<id da conta>/` na pasta do seu usuário), e a tecla do menu em `config/pitufosclient-keys.txt`.

Se algo impedir, uma janela "Los Pitufos" diz o motivo:

| Mensagem | O que fazer |
|---|---|
| `already loaded` | A DLL já está nesse jogo, ou o `.jar` do Los Pitufos está na pasta `mods`: tire o jar e abra o jogo de novo. |
| `This game is Minecraft ...` ou `No Minecraft was found` | O jogo é de uma versão que a DLL não tem, ou 1.21.11/1.8.9 sem Fabric. |
| `problems` | Um mod mudou algo que a DLL ainda não sabe seguir. |

Outros erros ficam no `logs/latest.log`, junto da linha `Injected: 46 game classes changed` quando dá certo. Uma linha `Hook without a place` diz qual função ficou de fora porque outro mod trocou o mesmo código; o resto funciona.

## Linux

`injetor/dist/pitufos-linux` é um arquivo só (x86_64, com glibc 2.35 ou mais nova, como Ubuntu 22.04) e leva o mesmo mod da DLL. Com o Minecraft já aberto, na pasta do arquivo:

```sh
chmod +x pitufos-linux
./pitufos-linux
```

Rode com o mesmo usuário do jogo, sem `sudo`. Com dois ou mais jogos abertos ele mostra uma lista numerada com a versão de cada um, pergunta em qual injetar e continua aberto para os outros (Enter fecha); `./pitufos-linux <pid>` injeta direto. Se algo impedir, o motivo sai no terminal.

Ele não mexe na memória do jogo: pede ao Java para carregar a biblioteca, como o `jcmd` faz (`cpp/linux.cpp`). O GitHub Actions (`.github/workflows/linux.yml`) compila com `linux/compilar.sh`, a partir da `pitufos.dll` da release `dll`, e testa no jogo real com `linux/testar.py`. Mudou a DLL: rode `publicar.bat`. Ele manda `pitufos.dll` e `injector.exe` para a release `dll` e dispara o workflow, que põe o `pitufos-linux` na mesma release depois dos testes.

### Minecraft 1.8.9 Rust

O `pitufos-linux` também entra no [Minecraft 1.8.9 Rust](https://github.com/MJMCPE/Minecraft-1.8.9-Rust), o jogo original, sem recompilar. Lá só existe o **Fullbright**: esse jogo não tem Java, então o menu e os outros módulos não carregam nele.

```sh
sudo ./pitufos-linux
```

Rode de novo para desligar. O `sudo` é preciso porque o Linux não deixa um programa mudar outro. Aqui ele muda, sim, a memória do jogo: troca o começo da função que calcula a luz (`cpp/rust_game.h`), e fechar o jogo desfaz tudo. O executável precisa ter os nomes das funções, como sai do `cargo build --release`. O teste é o `linux/testar_rust.py`.

## Compilar

Precisa de JDK 25, Rust (`x86_64-pc-windows-gnu`) e MinGW-w64 em `C:\mingw64` ou no PATH. O caminho do JDK fica em `gradle.properties`.

```powershell
& "C:\dir client\injetor\compilar.bat"
```

Com CMake 3.20 ou mais novo, os mesmos passos:

```powershell
cmake -S cpp -B build/cpp -G "MinGW Makefiles"
```

```powershell
cmake --build build/cpp
```

O build lê o mod de `../src` e deixa a DLL e o injetor em `dist`: mudou o mod, compile de novo.

## Como funciona

| Pasta | O que tem |
|---|---|
| `cpp/versions.h` | As versões que a DLL tem; o conteúdo de cada uma vem de `build/payload/<versão>.bin`. |
| `cpp/pitufos.cpp` | Acha a JVM do jogo, lê a versão (`version.json`; na 1.8.9, os nomes das classes) e inicia o `Boot` dela; define classes (JNI) e lê e troca as que já estão carregadas (JVMTI). |
| `cpp/injector.cpp` | Acha a janela do jogo, lê a versão no título e injeta com `LoadLibraryW`. |
| `java/net/fabricmc/` | Substitutos do que o mod usa da Fabric API: HUD, render, tick, comandos, teclas, telas e cliques. No build eles vão para `dev.pitufos.dll.fabricmc`, para não bater com a Fabric API do jogo. |
| `java/dev/pitufos/dll/` | `Boot` inicia o mod no jogo aberto e entrega ao mod os arquivos que ele lê com `getResourceAsStream`; `Game` é a parte que muda com a versão; `mixin/` dispara os eventos acima; `MemoryPack` entrega os assets da memória. |
| `java/dev/pitufos/client/` | Arquivos que substituem os do mod com o mesmo caminho (`Native`: o Rust já está ligado na DLL). |
| `payload.gradle`, `mc-1.21.11/`, `mc-1.8.9/` | O mesmo para as outras versões: `payload.gradle` compila o mod de cada uma e troca os nomes pelos que o Fabric usa no jogo. Na 1.21.11 os arquivos de `java/` são copiados com as trocas de `../mc-1.21.11/build.gradle`; o que está na pasta da versão substitui o de mesmo caminho. |
| `weaver/` | Roda dentro do jogo, num carregador separado (`Libraries`) com Mixin e ASM próprios: aplica os mixins às classes como os outros mods as deixaram e adapta o resultado à JVMTI. No build ele roda uma vez sobre o vanilla, para conferir, e monta o conteúdo da DLL. |

A JVM deixa trocar o corpo dos métodos de uma classe carregada, mas não adicionar métodos, campos ou interfaces. O weaver leva o que o Mixin adicionou para classes `<Alvo>$Pitufos`. Quando outro mod "embrulhou" um método com MixinExtras, o weaver segue o código até o lugar novo.

Mixin novo no mod: normalmente basta compilar. O weaver para com uma mensagem se encontrar algo que ainda não suporta, como um campo de instância que não seja `int` ou `boolean`. Para um evento novo da Fabric API, crie o substituto em `java/net/fabricmc/` e o gancho em `java/dev/pitufos/dll/mixin/`.
