# Pasta do servidor

Tudo que é preciso para montar o servidor de novo em qualquer Linux com Docker. O painel fica na pasta [telemetria](../telemetria/README.md), e o `instalar.sh` daqui sobe os dois.

| Arquivo | Para quê |
|---|---|
| `instalar.sh` | Monta ou atualiza o servidor e o painel |
| `docker-compose.yml` | Configuração do Minecraft e do painel no Docker |
| `mods.txt` | Lista que o instalador usa, com o código que confere cada arquivo |
| `MODS.md` | A mesma lista para ler, com a versão de cada mod |
| `backup.sh` e `restaurar.sh` | Guardam e voltam o servidor inteiro |
| `backup-automatico.sh` | Backup de todo dia às 5h, guardando os 3 últimos |
| `guardar-config.sh` | Copia as configurações dos mods para subir aqui |
| `mods/` | Os `.jar` dos nossos mods, que o instalador copia para o servidor |
| `formigas-mod/` e `spawn-mod/` | Código dos nossos mods de jogo |
| `dados-painel/` | Só no notebook: dados do painel, link do Discord e registro dos backups. Não vai para o GitHub |

## Montar ou atualizar

```
curl -fsSL https://raw.githubusercontent.com/Shanu7002/mine-server----/main/servidor/instalar.sh | bash
```

Na primeira vez ele pergunta a pasta do servidor e guarda a resposta em `.env`, que não vai para o GitHub.

**Antes da primeira vez no servidor que já existe:** confira se o `docker-compose.yml` tem tudo que o container atual usa (`docker inspect NOME`). O instalador para o container antigo, sem apagar, e sobe o novo com a mesma pasta. O mundo continua o mesmo.

Para voltar ao antigo: `docker compose down` nesta pasta e `docker start NOME`.

## Atualizar um mod

1. Troque a linha dele em `mods.txt` e em `MODS.md`.
2. Se o jogador também usa, troque o `id` em `usuarios/mods.json`.
3. Rode o `instalar.sh` no servidor e avise o grupo para rodar o comando dos jogadores.

## Colar uma construção pronta (WorldEdit)

1. Ponha o arquivo `.schem` ou `.schematic` em `config/worldedit/schematics`, dentro da pasta do servidor.
2. No jogo, com op: `//schem load NOME`, depois `//paste -a`. Para desfazer, `//undo`.

## Proteger o lobby (YAWP)

No jogo, com op. Troque X, Y e Z pelos cantos de cada área.

1. Crie as duas áreas:
   - `/yawp dim minecraft:overworld create local lobby Cuboid X1 Y1 Z1 X2 Y2 Z2`
   - `/yawp dim minecraft:overworld create local entorno Cuboid X1 Y1 Z1 X2 Y2 Z2`
2. No lobby, ninguém quebra nem coloca bloco:
   - `/yawp local minecraft:overworld lobby add flag break-blocks`
   - `/yawp local minecraft:overworld lobby add flag place-blocks`
   - `/yawp local minecraft:overworld lobby state priority 20`
3. Em volta, ninguém coloca bloco:
   - `/yawp local minecraft:overworld entorno add flag place-blocks`

A regra vale também para quem tem op. Para mexer no lobby, desligue com `/yawp local minecraft:overworld lobby state enable false` e ligue de novo com `true`. Faça o mesmo com `entorno`.

## Backup

Os backups ficam no computador do servidor, em `~/backups-minecraft`. Não vão para o GitHub.

```
bash backup.sh
bash restaurar.sh ~/backups-minecraft/ARQUIVO.tar.gz
```

O backup desliga o jogo enquanto copia. O `backup.sh`, feito à mão, nunca é apagado.

**Automático:** todo dia às 5h de Brasília, com avisos no chat 30, 15 e 5 minutos antes. Vai para `~/backups-minecraft/automaticos` e guarda só os 3 últimos dessa pasta. O mais velho só sai depois que a cópia nova foi feita e conferida. Se o Chunky estava gerando mapa, ele continua sozinho depois. Se faltar espaço no disco, o backup não é feito e nada é apagado.

- Fazer um agora, sem esperar: `bash backup-automatico.sh agora`
- Ver o que aconteceu no último: `cat dados-painel/backup-automatico.log`
- Desligar: ponha `BACKUP_AUTOMATICO=nao` no `.env` e rode o `instalar.sh`

Para guardar um automático para sempre, copie o arquivo para fora da pasta `automaticos`.

## Spawn no bloco exato

Fora do modo aventura, o jogo ignora a altura do `/setworldspawn` e põe a pessoa no bloco mais alto, ou seja, no teto do lobby. O mod `spawn-exato` (nosso, código em `spawn-mod`) resolve: com `/gamerule respawn_radius 0`, todo mundo nasce no bloco definido. Quem dormiu em cama continua nascendo na cama.

## Formigas

Barra no topo da tela com a temperatura do PC do Quinco e quantas formigas ele já cozinhou. Aparece para ele e para quem estiver a até 16 blocos. Se ele aceitou a [telemetria do PC](../telemetria/README.md#telemetria-dos-pcs), a temperatura é a de verdade. Senão, é de brincadeira: sobe quando ele anda, corre, bate, vai ao Nether, pega fogo ou cai na lava, e desce parado, na água ou na chuva. Não muda nada no jogo.

O mod reconhece o nick dele sozinho. Se não reconhecer, ou para pôr em outra pessoa:

```
/tag NICK add formiga
/tag NICK remove formiga
```

A contagem fica em `formigas.properties`, na pasta do servidor. Código em `formigas-mod`.
