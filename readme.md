# mine-server

Servidor de Minecraft 26.3 (Fabric) do grupo, num notebook com Docker, acessado pelo Tailscale.

| Pasta | Cuida de |
|---|---|
| [explicacao](explicacao/README.md) | Como funciona cada coisa do servidor |
| [usuarios](usuarios/README.md) | O que cada jogador instala |
| [servidor](servidor/README.md) | Minecraft, mods e backups |
| [telemetria](telemetria/README.md) | Painel da porta 8080 |
| [discord](discord/README.md) | Avisos no canal |

## Jogar

1. Feche o Minecraft e o launcher, abra o **PowerShell**, cole e dê Enter:

```
irm https://raw.githubusercontent.com/Shanu7002/mine-server----/main/usuarios/baixar.ps1 | iex
```

2. Abra o launcher, escolha a versão **fabric-loader-0.20.1-26.3** e jogue.

Para atualizar, rode o mesmo comando.

## Cuidar do servidor

No notebook, tudo fica em `~/mine`: `mine-server` (este repositório), `mcserver` (mundo, mods e config) e `backups-minecraft`.

Montar ou atualizar tudo:

```
curl -fsSL https://raw.githubusercontent.com/Shanu7002/mine-server----/main/servidor/instalar.sh | bash
```

| Para | Comando |
|---|---|
| Reiniciar o Minecraft | `docker restart minecraft` |
| Reiniciar o painel e os avisos | `docker restart painel` |
| Ver o log do servidor | `docker logs -f minecraft` |
| Fazer um backup | `bash ~/mine/mine-server/servidor/backup.sh` |
| Voltar um backup | `bash ~/mine/mine-server/servidor/restaurar.sh ~/mine/backups-minecraft/ARQUIVO.tar.gz` |
