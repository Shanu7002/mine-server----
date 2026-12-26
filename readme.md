# mine-server

repositorio para salvar mod e facilitar(dificultar) nossa vida

- **[usuarios](usuarios/INSTALAR.md):** tudo para quem vai jogar.
- **[servidor](servidor/README.md):** o Minecraft, os mods e os backups.
- **[telemetria](telemetria/README.md):** o painel da porta 8080 e os mods que mandam dados para ele.
- **[discord](discord/README.md):** os avisos no canal do Discord.

## Jogadores

Para jogar, feche o Minecraft, abra o PowerShell e cole:

```
irm https://raw.githubusercontent.com/Shanu7002/mine-server----/main/baixar.ps1 | iex
```

## No notebook do servidor

| Para | Comando |
|---|---|
| Montar ou atualizar tudo | `curl -fsSL https://raw.githubusercontent.com/Shanu7002/mine-server----/main/servidor/instalar.sh \| bash` |
| Reiniciar o Minecraft | `docker restart minecraft` |
| Reiniciar o painel e os avisos | `docker restart painel` |
| Ver o que o servidor está fazendo | `docker logs -f minecraft` |
| Fazer um backup | `bash ~/mine-server/servidor/backup.sh` |
| Voltar um backup | `bash ~/mine-server/servidor/restaurar.sh ~/backups-minecraft/ARQUIVO.tar.gz` |
