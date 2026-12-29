# Explicação

Como funciona cada coisa que o nosso servidor tem de diferente do Minecraft normal.

Cada arquivo tem três partes: **Como funciona**, para quem joga; **Comandos de op**, para quem cuida; e **Por dentro**, para quem mexe no código.

| Arquivo | Explica | Mod |
|---|---|---|
| [tarefas.md](tarefas.md) | As 18 tarefas, os níveis, as recompensas, as runas e a tag | `titulos` |
| [mercador.md](mercador.md) | A loja do lobby: níveis, preços, limites e a janela | `titulos` e `mercador` |
| [chefes.md](chefes.md) | Os chefes de evento e o que eles dão | `titulos` |
| [guia.md](guia.md) | O `/guide`, o livro e o atril | `titulos` |
| [lobby.md](lobby.md) | Onde todos nascem, o `/lobby` e a proteção | `spawn-exato` e YAWP |
| [skins.md](skins.md) | As skins do grupo | SkinRestorer |
| [painel.md](painel.md) | A página da porta 8080 | `painel_do_servidor` e `pc-do-jogador` |
| [formigas.md](formigas.md) | A barra de temperatura do PC do Quinco | `formigas` |

O resto já está explicado na pasta de cada um:

- Instalador dos jogadores: [usuarios](../usuarios/README.md)
- Backup, atualização automática e troca de mods: [servidor](../servidor/README.md)
- Avisos no Discord: [discord](../discord/README.md)

## Onde fica o código

O código do `titulos`, do `spawn-exato`, do `formigas` e do `mercador` fica em `servidor/mods-proprios`, uma pasta para cada. O dos mods do painel fica em `telemetria`.

Mudou uma regra? Mude o arquivo daqui na mesma alteração.
