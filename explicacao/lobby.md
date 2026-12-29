# Lobby

## Como funciona

- **Onde se nasce:** todos nascem no mesmo bloco do lobby. Quem dormiu em cama continua nascendo na cama.
- **`/lobby`:** leva você de volta. Fique 5 segundos parado e sem levar dano. Só dá para usar de novo depois de 5 minutos.
- **Proteção:** no lobby ninguém quebra nem coloca bloco, e em volta ninguém coloca.

No lobby ficam o altar das [tarefas](tarefas.md), o [mercador](mercador.md) e o atril do [guia](guia.md).

## Comandos de op

- `/setworldspawn`: fique em pé no bloco onde todos devem nascer e use.
- `/lobby set`: o `/lobby` passa a levar para onde você está. Sem isso, leva ao bloco do `/setworldspawn`.
- `/lobby unset`: volta ao bloco do `/setworldspawn`.

### Proteger o lobby (YAWP)

Troque X, Y e Z pelos cantos de cada área:

```
/yawp dim minecraft:overworld create local lobby Cuboid X1 Y1 Z1 X2 Y2 Z2
/yawp dim minecraft:overworld create local entorno Cuboid X1 Y1 Z1 X2 Y2 Z2
/yawp local minecraft:overworld lobby add flag break-blocks
/yawp local minecraft:overworld lobby add flag place-blocks
/yawp local minecraft:overworld lobby state priority 20
/yawp local minecraft:overworld entorno add flag place-blocks
```

Vale também para quem tem op. Para mexer no lobby, use `/yawp local minecraft:overworld lobby state enable false` e depois `true`. Faça o mesmo com `entorno`.

## Por dentro

Em `servidor/mods-proprios/spawn-mod`:

- `SpawnExato.java`: faz todos nascerem no bloco exato. Sem ele, fora do modo aventura, o jogo ignora a altura do `/setworldspawn` e põe a pessoa no teto do lobby.
- `Lobby.java`: o `/lobby`. Os 5 segundos (`ESPERA`) e os 5 minutos (`DESCANSO`) ficam no começo.
- **Dados:** o ponto do `/lobby set` fica em `lobby.properties`, na pasta do servidor. A espera de 5 minutos fica só na memória: reiniciar o servidor zera.
- A proteção do próprio Minecraft fica desligada no `docker-compose.yml` (`SPAWN_PROTECTION: "0"`), então só o YAWP decide.
