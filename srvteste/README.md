# Servidor de teste local

Paper 26.2 + GrimAC em `localhost:25565`, mundo superplano (40 de terra, bedrock no fundo), 16 bots em 6 warps.

Abrir: `iniciar.cmd`. Parar: `stop` na janela do servidor.

- `/warp crystal|cart|spear|uhc|pot|sword` (da o kit da warp), `/reload` refaz o chao.
- Todos sao imortais e quem entra ganha OP.

`server/` fica fora do git. Para montar de novo: `paper.jar` (26.2) nela, `eula.txt`, GrimAC, Vulcan (precisa do packetevents), LuckPerms, ViaVersion e ViaBackwards em `server/plugins`,
`server.properties` com `server-ip=127.0.0.1`, `online-mode=false` e o gerador flat; `bukkit.yml` com `connection-throttle: -1`;
ligar uma vez, `sh plugin/build.sh`, e `npm install` em `bots/`.

Alertas: Grim (`punishments.yml`, `1:1 [alert]`) e Vulcan (`alert-interval: 1`) avisam na primeira violacao e kickam na terceira, sem banir.
O grupo `default` do LuckPerms ve os alertas: `lp group default permission set X true` para `grim.alerts`, `grim.verbose`, `grim.brand`
(cada um tambem com `.enable-on-join`) e `vulcan.alerts`.
`connection.other-anticheat-support: true` no Vulcan. Com Grim e Vulcan juntos, no teste com bots so o Grim acusou e o Vulcan
ainda kickou um player uma vez; sozinho o Vulcan acusou Flight e Speed. Para testar o Vulcan, tire o `grim.jar` de `server/plugins`.
Hoje o Vulcan fica desligado em `server/plugins/off` (o kick dele junto do Grim derrubava players, com a mensagem de ReadTimeoutException).
