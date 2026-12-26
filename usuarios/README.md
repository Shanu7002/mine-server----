# Jogadores

O comando para instalar e atualizar está no [início](../readme.md#jogar). Quem baixou o repositório também pode abrir o `instalar.bat`.

A lista de mods fica em `mods.json`. Os que não estão no Modrinth vão em `mods/`.

## O que o instalador faz com a pasta de mods

- **Mod igual ao do servidor:** não mexe.
- **Mesmo mod em outra versão:** troca pela versão do servidor.
- **Mod que não é do servidor:** tira da pasta e avisa.

Nada é apagado. O que sai vai para `.minecraft\mods-antigos`, numa pasta com a data.

## Telemetria do PC (opcional)

O instalador pergunta se você quer ligar. Se responder S, o painel mostra aos seus amigos: temperatura, uso do processador, da placa de vídeo, da memória e do disco do jogo, se está na tomada, FPS e modelo do processador.

Só mede com o jogo aberto e neste servidor. Não vê arquivos, programas, senhas nem o que você faz fora do jogo. Para desligar, rode o comando de novo e responda N.
