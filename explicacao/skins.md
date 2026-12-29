# Skins do grupo

## Como funciona

Qualquer jogador troca a própria skin. Não precisa instalar nada:

```
/skin set grupo NOME
```

![Prévia das skins](../servidor/skins/previa.jpg)

Nomes: `apotheosis`, `astronauta`, `capivara`, `cavaleiro`, `dedetizador`, `mago`, `minerador`, `naruto_gaymer`, `numeroab`, `patrulheiro`, `shanu7002` e `viking`.

Quem entra pela primeira vez ganha a sua, se tiver uma, ou uma das outras.

## Comandos de op

- `/skin set grupo NOME NICK`: troca a skin de outra pessoa

## Por dentro

Usa o mod SkinRestorer. O `servidor/scripts/por-skins.sh` leva os PNGs para ele a cada `instalar.sh`.

- **Skin nova:** ponha um PNG de 64x64 em `servidor/skins`, sem espaço nem acento no nome, e rode o `instalar.sh`.
- **Skin de alguém:** acrescente `NICK SKIN` ao `servidor/skins/donos.txt`.
- O painel lê as skins que o SkinRestorer guardou.
