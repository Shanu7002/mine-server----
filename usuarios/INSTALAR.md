# Para jogar no servidor (Minecraft 26.3, Fabric)

1. Feche o Minecraft e o launcher.
2. Abra o **PowerShell**, cole isto e dê Enter:

```
irm https://raw.githubusercontent.com/Shanu7002/mine-server----/main/baixar.ps1 | iex
```

3. Abra o launcher, escolha a versão **fabric-loader-0.20.1-26.3** e jogue.

Para atualizar, rode o mesmo comando de novo.

## O que ele faz com a pasta de mods

- **Mod igual ao do servidor:** não mexe.
- **Mesmo mod em outra versão:** troca pela versão do servidor.
- **Mod que não é do servidor:** tira da pasta e avisa.

Nada é apagado. O que sai vai para `.minecraft\mods-antigos`, numa pasta com a data.

Quem baixou ou clonou o repositório também pode abrir o `instalar.bat`.
