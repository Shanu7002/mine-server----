# Servidor

Os comandos do dia a dia estão no [início](../readme.md#cuidar-do-servidor). O `instalar.sh` monta ou atualiza o Minecraft e o painel em qualquer Linux com Docker.

O `instalar.sh` e o `backup-automatico.sh` só chamam, em ordem, os passos da pasta `scripts/`. Para mudar um passo, mexa só no arquivo dele.

Na primeira vez ele pergunta a pasta do servidor e guarda a resposta em `.env`. Pastas soltas no `~` vão para `~/mine`. O `.env` e o `dados-painel/` (dados do painel, link do Discord e registro dos backups) ficam só no notebook.

**Se já existe um servidor de antes:** confira se o `docker-compose.yml` tem tudo que o container atual usa (`docker inspect NOME`). O instalador para o antigo, sem apagar, e sobe o novo com a mesma pasta e o mesmo mundo. Para voltar: `docker compose down` nesta pasta, devolva a pasta do servidor para onde estava, se ela foi para `~/mine`, e `docker start NOME`.

## Mods

O servidor usa os de `mods.txt`. Os nossos ficam em `mods-proprios/`, com o `.jar` pronto e o código. O código dos mods do painel fica em [telemetria](../telemetria/README.md).

Para atualizar um mod:

1. Troque a linha dele em `mods.txt`.
2. Se o jogador também usa, troque o `id` em `usuarios/mods.json`.
3. Rode o `instalar.sh` e avise o grupo para rodar o comando dos jogadores.

O `guardar-config.sh` copia as configurações dos mods para subir aqui.

## Backup

Ficam no notebook, em `~/mine/backups-minecraft`. O jogo desliga enquanto copia. Os feitos à mão nunca são apagados.

**Automático:** todo dia às 5h de Brasília, com avisos no chat 30, 15 e 5 minutos antes. Vai para a subpasta `automaticos`, que guarda só os 3 últimos. O mais velho só sai depois que a cópia nova foi conferida. Se faltar espaço no disco, o backup não é feito e nada é apagado. Para guardar um para sempre, copie para fora dessa pasta.

- Fazer um agora: `bash backup-automatico.sh agora`
- Ver o que aconteceu no último: `cat dados-painel/backup-automatico.log`
- Desligar: ponha `BACKUP_AUTOMATICO=nao` no `.env` e rode o `instalar.sh`

## No jogo, com op

### Idioma

As mensagens dos nossos mods, os avisos de backup e as do SkinRestorer saem em inglês para todos. Os textos do próprio Minecraft (itens, conquistas, respostas de comandos) seguem o idioma escolhido em cada PC: em **Options > Language**, use **English (US)**.

### Spawn no bloco exato

Fora do modo aventura, o jogo ignora a altura do `/setworldspawn` e põe a pessoa no teto do lobby. Com o nosso mod `spawn-exato`, todo mundo nasce no bloco definido, seja qual for o `respawn_radius`: fique em pé nele e use `/setworldspawn`. Quem dormiu em cama continua nascendo na cama.

### Comando /lobby

Qualquer jogador usa, sem op. Precisa ficar 5 segundos parado e sem levar dano, e só dá para usar de novo depois de 5 minutos. Leva ao bloco do `/setworldspawn`. Para levar a outro ponto, vá até ele com op e use `/lobby set`. O `/lobby unset` volta ao spawn.

### Skins do grupo

Qualquer jogador troca a própria skin, sem op:

```
/skin set grupo NOME
```

![Prévia das skins](skins/previa.jpg)

Nomes: `apotheosis`, `astronauta`, `capivara`, `cavaleiro`, `dedetizador`, `mago`, `minerador`, `naruto_gaymer`, `numeroab`, `patrulheiro`, `shanu7002` e `viking`. Quem entra pela primeira vez ganha a skin que está com o nick dele em `skins/donos.txt`, ou uma das outras. Fica tudo no servidor: o jogador não instala nada. Só quem tem op muda a skin de outro: escreva o nick no fim do comando. Para criar outra, ponha um PNG de 64x64 em `skins/`, sem espaço nem acento no nome, e rode o `instalar.sh`. Se for de alguém, acrescente `NICK SKIN` ao `donos.txt`.

### Colar uma construção pronta (WorldEdit)

1. Ponha o arquivo `.schem` ou `.schematic` em `config/worldedit/schematics`, dentro da pasta do servidor.
2. `//schem load NOME`, depois `//paste -a`. Para desfazer, `//undo`.

### Proteger o lobby (YAWP)

Troque X, Y e Z pelos cantos de cada área. No lobby ninguém quebra nem coloca bloco, e em volta ninguém coloca:

```
/yawp dim minecraft:overworld create local lobby Cuboid X1 Y1 Z1 X2 Y2 Z2
/yawp dim minecraft:overworld create local entorno Cuboid X1 Y1 Z1 X2 Y2 Z2
/yawp local minecraft:overworld lobby add flag break-blocks
/yawp local minecraft:overworld lobby add flag place-blocks
/yawp local minecraft:overworld lobby state priority 20
/yawp local minecraft:overworld entorno add flag place-blocks
```

A proteção do próprio Minecraft fica desligada no `docker-compose.yml` (`SPAWN_PROTECTION: "0"`), então só o YAWP decide.

Vale também para quem tem op. Para mexer no lobby, use `/yawp local minecraft:overworld lobby state enable false` e depois `true`. Faça o mesmo com `entorno`.

### Formigas

Barra com a temperatura do PC do Quinco e quantas formigas ele já cozinhou. Aparece para ele e para quem estiver a até 16 blocos. Se ele aceitou a telemetria, a temperatura é a de verdade. Senão, é de brincadeira e muda com o que ele faz no jogo.

O mod reconhece o nick dele. Para pôr ou tirar de outra pessoa: `/tag NICK add formiga` e `/tag NICK remove formiga`. A contagem fica em `formigas.properties`, na pasta do servidor.
