# Servidor

Os comandos do dia a dia estão no [início](../readme.md#cuidar-do-servidor). O `instalar.sh` monta ou atualiza o Minecraft e o painel em qualquer Linux com Docker.

O `instalar.sh` e o `backup-automatico.sh` só chamam, em ordem, os passos da pasta `scripts/`. Para mudar um passo, mexa só no arquivo dele.

Na primeira vez ele pergunta a pasta do servidor e guarda a resposta em `.env`. Pastas soltas no `~` vão para `~/mine`. O `.env` e o `dados-painel/` (dados do painel, link do Discord e registro dos backups) ficam só no notebook.

**Se já existe um servidor de antes:** confira se o `docker-compose.yml` tem tudo que o container atual usa (`docker inspect NOME`). O instalador para o antigo, sem apagar, e sobe o novo com a mesma pasta e o mesmo mundo. Para voltar: `docker compose down` nesta pasta, devolva a pasta do servidor para onde estava, se ela foi para `~/mine`, e `docker start NOME`.

## Mods

O servidor usa os de `mods.txt`. Os nossos ficam em `mods-proprios/`, com o `.jar` pronto e o código. O `.jar` do botão de runas (`runas-mod`) fica em `usuarios/mods`, porque só o jogador usa. O do mercador (`mercador-mod`) também fica lá, mas o servidor usa o mesmo arquivo. O código dos mods do painel fica em [telemetria](../telemetria/README.md).

Para atualizar um mod:

1. Troque a linha dele em `mods.txt`.
2. Se o jogador também usa, troque o `id` em `usuarios/mods.json`.
3. Rode o `instalar.sh` e avise o grupo para rodar o comando dos jogadores.

O `guardar-config.sh` copia as configurações dos mods para subir aqui.

## Atualização automática

De 5 em 5 minutos, o notebook confere o GitHub. **Commit novo na `main` vai para o servidor sozinho**, então só suba o que já foi testado.

- Só reinicia o jogo se mudou mod, configuração, script ou skin. Com gente jogando, avisa no chat 1 minuto antes.
- Se a versão nova não ligar em uns 10 minutos, volta para a anterior e não tenta de novo o mesmo commit. O conserto vai num commit novo.
- O Discord avisa quando atualizou e quando deu errado.
- Das 4h às 6h não atualiza, por causa do backup.
- Conferir agora: `bash atualizacao-automatica.sh agora`
- Ver o que aconteceu na última: `cat dados-painel/atualizacao-automatica.log`
- Desligar: ponha `ATUALIZACAO_AUTOMATICA=nao` no `.env` e rode o `instalar.sh`

Quem pode mudar a `main` manda no que roda neste notebook. Dê acesso ao repositório só a quem é do grupo.

## Backup

Ficam no notebook, em `~/mine/backups-minecraft`. O jogo desliga enquanto copia. Os feitos à mão nunca são apagados.

**Automático:** todo dia às 5h de Brasília, com avisos no chat 30, 15 e 5 minutos antes. Vai para a subpasta `automaticos`, que guarda só os 3 últimos. O mais velho só sai depois que a cópia nova foi conferida. Se faltar espaço no disco, o backup não é feito e nada é apagado. Para guardar um para sempre, copie para fora dessa pasta.

- Fazer um agora: `bash backup-automatico.sh agora`
- Ver o que aconteceu no último: `cat dados-painel/backup-automatico.log`
- Desligar: ponha `BACKUP_AUTOMATICO=nao` no `.env` e rode o `instalar.sh`

## No jogo, com op

Tarefas, mercador, chefes, guia, lobby, skins e formigas estão em [explicacao](../explicacao/README.md), com os comandos de cada um.

### Idioma

Cada jogador vê o jogo, os nossos mods e os avisos de backup no idioma que escolheu em **Options > Language**. Os nossos textos existem em inglês e em português do Brasil. Em qualquer outro idioma, saem em inglês. Só as mensagens do SkinRestorer ficam em inglês para todos.

Os textos ficam na pasta `data/.../lang` de cada mod nosso. Quem traduz é a Server Translations API, que vem dentro do Universal Graves: sem ele, os nossos mods não abrem.

### Colar uma construção pronta (WorldEdit)

1. Ponha o arquivo `.schem` ou `.schematic` em `config/worldedit/schematics`, dentro da pasta do servidor.
2. `//schem load NOME`, depois `//paste -a`. Para desfazer, `//undo`.
