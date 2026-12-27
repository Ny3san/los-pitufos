# Los Pitufos em uma DLL

`pitufos.dll`, na pasta `dist` do projeto, leva o mod inteiro: classes Java, imagens, sons, shaders e a biblioteca em Rust. Ela funciona no **Minecraft 26.2 (x64)** com Fabric e outros mods, como no OneClient, e também no vanilla. O `.jar` do Los Pitufos não pode estar na pasta `mods`.

## Injetar

1. Abra o Minecraft 26.2, por exemplo a instância Custom do OneClient. Injete com a janela já aberta: enquanto ele carrega, na tela inicial ou dentro de um mundo.
2. Injete. Não precisa de PID nem de abrir a pasta: o injetor acha a janela do Minecraft 26.2 e ignora outras versões abertas.

   ```powershell
   & "C:\dir client\dist\injector.exe"
   ```

   Com duas janelas da 26.2 abertas, ele mostra o PID de cada uma; ponha o PID certo no final do comando.

3. A tela de carregamento aparece por alguns segundos, porque o jogo recarrega os recursos. Depois, Shift direito abre o menu dentro de um mundo.

Se o Shift direito abrir o OneConfig no lugar do menu, os dois estão na mesma tecla: apague ou troque a tecla do OneConfig nas opções dele, ou troque a do Los Pitufos em Controles.

O [minecraft-injector](https://github.com/onetruetater/minecraft-injector) recebe primeiro a DLL e depois o PID (`Get-Process javaw | Select-Object Id, MainWindowTitle`). Passe sempre o PID nele: sem ele, o programa pega a primeira janela com "Minecraft" no título, que pode ser outro jogo ou uma aba do navegador.

A DLL vale até o jogo fechar; na próxima vez, injete de novo. As configs ficam em `config/pitufosclient/` na pasta do jogo, iguais às do mod, e a tecla do menu em `config/pitufosclient-keys.txt`.

Se algo impedir, uma janela "Los Pitufos" diz o motivo:

| Mensagem | O que fazer |
|---|---|
| `already loaded` | A DLL já está nesse jogo, ou o `.jar` do Los Pitufos está na pasta `mods`: tire o jar e abra o jogo de novo. |
| `ClassNotFoundException net.minecraft...` ou `problems` | O jogo é de outra versão, ou um mod mudou algo que a DLL ainda não sabe seguir. |

Outros erros ficam no `logs/latest.log`, junto da linha `Injected: 46 game classes changed` quando dá certo. Uma linha `Hook without a place` diz qual função ficou de fora porque outro mod trocou o mesmo código; o resto funciona.

## Compilar

Precisa de JDK 25, Rust (`x86_64-pc-windows-gnu`) e MinGW-w64 em `C:\mingw64` ou no PATH. O caminho do JDK fica em `gradle.properties`.

```powershell
& "C:\dir client\dll\compilar.bat"
```

Com CMake 3.20 ou mais novo, os mesmos passos:

```powershell
cmake -S cpp -B build/cpp -G "MinGW Makefiles"
```

```powershell
cmake --build build/cpp
```

O build lê o mod de `../src` e deixa a DLL e o injetor em `../dist`: mudou o mod, compile de novo.

## Como funciona

| Pasta | O que tem |
|---|---|
| `cpp/pitufos.cpp` | Acha a JVM do jogo e inicia o `Boot`; define classes (JNI) e lê e troca as que já estão carregadas (JVMTI). |
| `cpp/injector.cpp` | Injetor simples com `LoadLibraryW`. |
| `java/net/fabricmc/` | Substitutos do que o mod usa da Fabric API: HUD, render, tick, comandos, teclas, telas e cliques. No build eles vão para `dev.pitufos.dll.fabricmc`, para não bater com a Fabric API do jogo. |
| `java/dev/pitufos/dll/` | `Boot` inicia o mod no jogo aberto; `mixin/` dispara os eventos acima; `MemoryPack` entrega os assets da memória. |
| `java/dev/pitufos/client/` | Arquivos que substituem os do mod com o mesmo caminho (`Native`: o Rust já está ligado na DLL). |
| `weaver/` | Roda dentro do jogo, num carregador separado (`Libraries`) com Mixin e ASM próprios: aplica os mixins às classes como os outros mods as deixaram e adapta o resultado à JVMTI. No build ele roda uma vez sobre o vanilla, para conferir, e monta o conteúdo da DLL. |

A JVM deixa trocar o corpo dos métodos de uma classe carregada, mas não adicionar métodos, campos ou interfaces. O weaver leva o que o Mixin adicionou para classes `<Alvo>$Pitufos`. Quando outro mod "embrulhou" um método com MixinExtras, o weaver segue o código até o lugar novo.

Mixin novo no mod: normalmente basta compilar. O weaver para com uma mensagem se encontrar algo que ainda não suporta, como um campo de instância que não seja `int`. Para um evento novo da Fabric API, crie o substituto em `java/net/fabricmc/` e o gancho em `java/dev/pitufos/dll/mixin/`.
