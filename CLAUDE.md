# Regras do projeto

Servidor de Minecraft de um grupo de amigos. A ideia é jogar Minecraft, não jogar o mod: na dúvida, fica o vanilla.
Quem revisa o código é um programador do grupo. Ele precisa entender cada mudança lendo uma vez.

## Antes de escrever código

1. Leia em `explicacao/` como funciona a parte que vai mudar, depois o código dela, e procure no repositório se já existe algo que faça isso. Use o que existe.
2. Veja se dá para resolver sem código: recurso do próprio Minecraft, configuração de um mod já instalado, biblioteca padrão.
3. Escolha a solução com menos partes. Se o pedido levar a algo complicado, diga isso e proponha o caminho simples antes de fazer.

## Código

- Faça só o que foi pedido. Nada de opção, parâmetro ou camada "para o futuro".
- Não refatore de passagem. Problema fora do pedido: avise, não mexa.
- Não copie e cole. Se o trecho já existe em outro arquivo, extraia e use nos dois.
- Não crie classe, interface ou função usada uma vez só, a não ser que ela deixe o código mais fácil de ler.
- Simples não é espremido: uma instrução por linha, até 120 colunas, sem ternário dentro de ternário.
- Nomes dizem o que a coisa é. Letra solta só em laço ou lambda curto. Nomes em português, sem acento.
- O que pertence a uma coisa fica junto: um chefe, uma tarefa ou uma troca nova deve pedir mudança no menor número de lugares.
- Trate só erro que pode acontecer de verdade. Não esconda erro com `catch` vazio.
- Apague o que deixou de ser usado. O histórico fica no git.
- Sem comentário que repete o código. Só fica o que evita um erro que o código não mostra.
- Todo código novo segue estas regras. O antigo não se reescreve só por estética: melhore apenas o trecho que o pedido já faz mudar.

## Leve para o servidor

O servidor roda num notebook, junto com o painel.

- Prefira evento a verificação repetida. Se precisar repetir, uma vez por segundo, não a cada tick.
- Não percorra todas as entidades, chunks ou inventários do mundo em código que se repete.
- Nada de arquivo ou rede na thread do jogo durante a partida.
- Mod ou dependência nova só se o ganho for claro. Prefira o que o jogador não precisa instalar.

## Regras que o código não mostra

- **Commit na `main` vai sozinho para o servidor em 5 minutos.** Commit e push só quando pedirem.
- Texto para o jogador vai em `data/<mod>/lang`, com as mesmas chaves em `pt_br.json` e `en_us.json`.
- Mudou um mod nosso: suba a versão no `fabric.mod.json`, gere o `.jar` e troque nome e SHA-1 em `servidor/mods.txt`. O `.jar` tem que sair do código que está no repositório.
- Mudou como algo funciona: atualize o arquivo dele em `explicacao/` na mesma alteração e, se o jogador percebe, os textos do `/guide`. Coisa nova ganha um arquivo novo lá.

## Antes de entregar

1. Releia o diff como quem vai revisar e corte o que não faz falta.
2. Compile e teste o que mudou. Diga o que testou e o que não testou.
3. Resuma em poucas linhas, sem elogiar o próprio trabalho.
