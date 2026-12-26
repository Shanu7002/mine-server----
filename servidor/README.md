# Pasta do servidor

Tudo que é preciso para montar o servidor de novo em qualquer Linux com Docker.

| Arquivo | Para quê |
|---|---|
| `instalar.sh` | Monta ou atualiza o servidor e o painel |
| `docker-compose.yml` | Configuração do Minecraft e do painel no Docker |
| `mods.txt` | Lista que o instalador usa, com o código que confere cada arquivo |
| `MODS.md` | A mesma lista para ler, com a versão de cada mod |
| `backup.sh` e `restaurar.sh` | Guardam e voltam o servidor inteiro |
| `guardar-config.sh` | Copia as configurações dos mods para subir aqui |
| `painel/` | Painel de telemetria |
| `mods/` e `painel-mod/` | Mod próprio que entrega o ping ao painel e salva as estatísticas, e o código dele |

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

## Backup

Os backups ficam no computador do servidor, em `~/backups-minecraft`. Não vão para o GitHub.

```
bash backup.sh
bash restaurar.sh ~/backups-minecraft/ARQUIVO.tar.gz
```

O backup desliga o jogo enquanto copia e não apaga os antigos.

## Painel

Abre em `http://IP-DO-TAILSCALE:8080`, só para quem está no Tailscale ou na rede da casa. Não abra a porta 8080 no roteador. Guarda 24 horas de histórico e só lê o servidor, sem mandar comandos.
