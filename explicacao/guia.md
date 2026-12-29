# Guia do servidor

## Como funciona

Explica dentro do jogo, com imagens e botões, as tarefas, as runas, os chefes e os comandos. Não precisa instalar nada. Abre de três jeitos:

- `/guide`, em qualquer lugar
- O livro que cada um ganha ao entrar pela primeira vez. Quem perdeu usa `/guide book`
- O atril do lobby

Tem uma página para cada assunto, uma para cada tarefa e uma para cada chefe.

## Comandos de op

- `/guide set`: põe o atril onde você está
- `/guide unset`: tira

## Por dentro

- **Código:** `servidor/mods-proprios/titulos-mod/Guia.java`. Usa as janelas do próprio Minecraft.
- **Textos:** `data/titulos/lang`, no mesmo mod, nas chaves que começam com `titulos.guia`. São dois arquivos, `pt_br.json` e `en_us.json`, com as mesmas chaves.
- **Assunto novo:** uma linha em `ASSUNTOS` e os textos.
- As páginas de tarefa e de chefe saem de `Caminho.java` e `Chefe.java`. As metas e a vida vêm do código, mas o resto é texto: mudou uma regra, confira se o guia ainda diz a verdade.
- A mensagem de boas-vindas, que aparece toda vez que alguém entra, também sai daqui.
