# Chefes de evento

## Como funciona

A cada 30 minutos com alguém jogando, um chefe aparece num ponto do mapa, com aviso no chat e no Discord. O primeiro vem 15 minutos depois de o servidor ligar. Só existe um por vez. O `/boss` mostra onde ele está.

- **Onde:** no Overworld, até 3.000 blocos do spawn, a uma distância de 300 a 1.200 blocos de algum jogador. Nunca perto do lobby, das camas de quem está jogando ou de terreno já usado.
- **Quando acorda:** com alguém a 150 blocos ou ao levar dano.
- **Quando vai embora:** depois de 10 minutos sem ninguém a 150 blocos.
- **Tipo:** são 16, e todos passam antes de algum repetir.

Nenhum golpe quebra bloco.

### Níveis

A força depende só do nível.

| Nível | Chance | Vida | O que muda |
|---|---|---|---|
| 1 | 30% | 80 | Só os golpes do tipo dele. Armadura de ferro dá conta |
| 2 | 25% | 180 | Igual, mais forte |
| 3 | 20% | 380 | Desvia de parte das flechas, recua depois de apanhar de perto e bate no chão |
| 4 | 15% | 700 | Com metade da vida, empurra todos e fica mais rápido |
| 5 | 10% | 1.000 | Solta o rugido. Com 25% da vida, foge uma vez e se cura até alguém acertar |

- **Pancada no chão:** um círculo de fogo avisa um segundo antes. Saia dele ou pule. Quem é pego voa e fica 5 segundos sem escudo.
- **Rugido:** marca o lugar 2 segundos antes e vai em linha reta. Passa por parede e armadura: saia da frente.

### Recompensa

Quem tirou pelo menos 5% da vida ganha os pontos de [Desafiante](tarefas.md), XP e a sua própria janela de itens, que abre quando o chefe morre. O que você não pegar cai no chão ao fechar. Quem estiver morto ou fora do servidor recebe quando voltar.

1. **O item do chefe**, no nível dele. Só se consegue assim. Do 3 em diante, cada nível dá um efeito a mais.
2. **Dois itens comuns.**
3. **Itens difíceis de achar:** 20% de chance no nível 1 e 45% no 2. Um garantido no 3, um ou dois no 4 e dois no 5.
4. **Um item único**, como o Tridente do Abismo: 8% no nível 3, 20% no 4 e 40% no 5.

### Os chefes

| Chefe | Como luta | Item | Efeito do item |
|---|---|---|---|
| Rei Podre | Rápido, salta em quem está longe. Do 3, chama zumbis | Coroa do Rei Podre | Mobs ignoram quem veste, até serem atacados: zumbis, depois esqueletos, phantoms, aranhas e creepers, um grupo por nível. No 4, os zumbis defendem a pessoa |
| Arqueiro da Tormenta | Leque de flechas. Do 3, elas deixam lento e ele teleporta para longe | Arco da Tormenta | A flecha chama um raio no alvo, sem fogo. No 3 acerta em volta, no 4 atira três flechas, no 5 tem Infinidade |
| Aranha Fantasma | Aparece nas costas e envenena. Do 3, chama aranhas. No 5, cega | Adaga Fantasma | O clique direito teleporta para a frente. No 3 o golpe seguinte dói mais, no 4 envenena, no 5 fica invisível |
| Carrasco | Gira a foice, empurra e causa decomposição. Do 4, puxa quem está longe | Foice do Carrasco | Mata na hora o monstro com pouca vida. Não vale para chefes. No 3 cura, no 5 a alma explode |
| Senhor da Guerra | Marca o chão e chama um raio ali um segundo depois. Também salta | Machado de Guerra | O clique direito dá Força ao grupo em volta. No 3 dá Resistência, no 4 Velocidade, no 5 joga os monstros para longe |
| Invocador | Presas sobem do chão. Do 3, chama vexes. Do 4, puxa você | Varinha do Invocador | O clique direito teleporta de 8 a 20 blocos, conforme o nível, e gasta fome. No 3 a queda fica lenta, no 4 empurra os monstros de onde chega, no 5 gasta metade da fome |

Os outros 10 não estão aqui de propósito, para não estragar a surpresa. O que cada um faz está no `/guide`.

## Comandos de op

- `/boss spawn NÍVEL [TIPO]`: põe um chefe a 12 blocos de você, para testar. Tira o que estiver lá, sem recompensa.
- `/boss remove`: tira o chefe

## Por dentro

Tudo em `servidor/mods-proprios/titulos-mod`:

| Arquivo | Faz |
|---|---|
| `Chefe.java` | Os dados de cada chefe: bicho, arma e item |
| `Invasor.java` | Quando e onde aparece, vida, dano, golpes comuns do nível 3 em diante e os golpes dos 6 da tabela |
| `Chefes.java` | Os golpes dos outros 10 |
| `Dano.java` | Quanto cada um tirou, para os 5% |
| `Recompensas.java` | O sorteio e a janela |
| `Reliquia.java` | O item de cada chefe e o poder dele |

- **Tempos, chances, vida e dano:** no começo de `Invasor.java`.
- **Itens sorteados e as chances:** no começo de `Recompensas.java`.
- **Chefe novo:** uma entrada em `Chefe.java`, os golpes em `Chefes.segundo`, o poder em `Reliquia.java` e os textos nos dois arquivos de `data/titulos/lang`, com os do guia.
- **Dados:** a recompensa que ainda não abriu fica em `titulos.json`. O chefe não é salvo: se o servidor desligar, ele some.
- **Cuidado:** o painel lê no log a frase em inglês que anuncia o chefe (`CHEFE`, em `telemetria/painel/painel.py`) para avisar no Discord. Mudou o texto em `en_us.json`? Mude lá também.
