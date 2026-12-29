# Tarefas, recompensas, runas e tag

## Como funciona

Você joga normalmente e o progresso conta sozinho. São 18 tarefas, com 5 níveis cada. O nível que você alcançou nunca cai.

| Tarefa | O que conta | I | II | III | IV | V |
|---|---|---|---|---|---|---|
| Andarilho | Blocos andando, correndo ou agachado | 1.000 | 10.000 | 50.000 | 200.000 | 500.000 |
| Nadador | Blocos nadando ou andando na água | 1.000 | 5.000 | 20.000 | 60.000 | 150.000 |
| Aviador | Blocos voando de élitro | 10.000 | 100.000 | 500.000 | 1.500.000 | 3.000.000 |
| Minerador | Pedra, ardósia ou netherrack quebrados | 1.000 | 10.000 | 30.000 | 60.000 | 100.000 |
| Exterminador | Monstros mortos | 100 | 1.000 | 5.000 | 15.000 | 50.000 |
| Caçador de Chefes | Wither, Dragão, Warden e Guardião-mestre | 1 | 3 | 10 | 25 | 50 |
| Fazendeiro | Colheitas maduras | 200 | 2.000 | 10.000 | 30.000 | 100.000 |
| Imortal | Horas sem morrer | 2 | 5 | 10 | 20 | 40 |
| Pescador | Pescarias | 10 | 50 | 200 | 500 | 1.000 |
| Lenhador | Troncos quebrados | 100 | 1.000 | 5.000 | 15.000 | 40.000 |
| Arqueiro | Monstros mortos com flecha | 50 | 300 | 1.500 | 5.000 | 15.000 |
| Construtor | Blocos colocados | 500 | 5.000 | 20.000 | 50.000 | 100.000 |
| Explorador | Estruturas diferentes encontradas | 10 | 50 | 100 | 200 | 300 |
| Cavaleiro | Blocos montado em cavalo, porco, lavagante, náutilo ou ghast feliz | 1.000 | 10.000 | 50.000 | 150.000 | 400.000 |
| Comerciante | Trocas com aldeões e com o mercador | 10 | 50 | 150 | 300 | 600 |
| Encantador | Itens encantados na mesa | 5 | 20 | 60 | 150 | 300 |
| Gourmet | Refeições | 50 | 250 | 1.000 | 3.000 | 8.000 |
| Desafiante | Pontos de [chefe de evento](chefes.md): o nível dele | 1 | 10 | 30 | 75 | 150 |

Chefe conta para quem tirou pelo menos 5% da vida dele, e não só para quem deu o último golpe.

### Recompensas

Cada nível dá um item, mais forte que o anterior. Pegue no **altar do lobby**, só nele.

- Cada nível é entregue uma vez só. Item perdido ou destruído não volta.
- Nenhum item tem dono: dá para dar, emprestar e guardar.
- Os itens dos níveis anteriores continuam com você.

Nove tarefas dão um equipamento que não quebra:

| Tarefa | Item | No nível V |
|---|---|---|
| Andarilho | Bota | Velocidade III, sobe blocos sem pular e não leva dano de queda |
| Nadador | Capacete | Respira e anda rápido na água |
| Aviador | Élitro e foguetes | Protege como armadura de netherita, com 192 foguetes |
| Minerador | Picareta | Eficiência VII e Fortuna V |
| Exterminador | Espada | Afiação VII, Pilhagem V e cura 1 coração por morte |
| Fazendeiro | Enxada | O clique direito colhe 7x7 e as plantações em volta crescem mais rápido |
| Pescador | Vara | Isca IV e Sorte do Mar VIII |
| Lenhador | Machado | Eficiência VII e Afiação VI |
| Arqueiro | Arco | Força VIII, Infinidade e Chama |

As outras nove dão uma runa.

### Runas

Runa é um item que dá um efeito a quem está com ela, sem segurar.

| Runa | Vem de | Efeito |
|---|---|---|
| Vida | Caçador de Chefes | +1 coração por nível |
| Regeneração | Imortal | Fora de briga, cura meio coração a cada 10, 5, 4, 3 ou 2 s. Do III em diante, escapa da morte uma vez a cada 24, 12 ou 6 horas |
| Alcance | Construtor | Alcança 1 bloco a mais por nível |
| Expedição | Explorador | A fome cai 10% mais devagar por nível. Do III em diante, dá visão noturna |
| Montaria | Cavaleiro | A montaria anda 12% mais rápido e pula 6% mais por nível |
| Comércio | Comerciante | Abre o [mercador](mercador.md) |
| Experiência | Encantador | +20% de XP por nível |
| Banquete | Gourmet | Comer cura 1 coração por nível |
| Força | Desafiante | +10% de dano de ataque por nível |

Ela funciona no inventário ou no espaço de runas, que abre com `/runes` ou com o botão do inventário. São 9 lugares, um para cada tipo, e quem morre não perde o que está ali. Todas valem ao mesmo tempo. Duas do mesmo tipo não somam: vale a de maior nível.

### Tag

É o nome colorido ao lado do nick. Cada tarefa em que você tem nível libera uma. Escolha com `/badge`, ou fique sem nenhuma. O número acompanha o nível.

### Comandos

- `/tasks`: níveis, progresso e o que falta pegar
- `/runes`: espaço de runas
- `/badge`: escolhe a tag

## Comandos de op

- `/tasks altar set`: põe o altar onde você está. `/tasks altar unset` tira.
- `/tasks give TAREFA NÍVEL [NICK]`: entrega a recompensa sem contar como retirada. Para testar.
- `/tasks level TAREFA NÍVEL [NICK]`: muda o nível, de 0 a 5, e o progresso segue dali. A pessoa precisa estar no servidor. Os itens que ela já pegou continuam com ela, e se conquistar o nível de novo pode retirar outra vez.

Nos comandos, o nome da tarefa é em inglês, como `wanderer` e `miner`. O jogo completa com Tab.

## Por dentro

Tudo em `servidor/mods-proprios/titulos-mod`:

| Arquivo | Faz |
|---|---|
| `Caminho.java` | As tarefas: metas, o que conta e o item de cada nível |
| `Titulos.java` | Liga o mod, os comandos, a conferência dos níveis e a tag no nick |
| `Ficha.java` | O que se sabe de cada jogador, e a gravação |
| `Itens.java` | Fabrica, entrega e reconhece recompensas e runas |
| `Poderes.java` | O efeito das runas e dos itens |
| `Bolsa.java` | O espaço de runas |
| `Altar.java`, `Ponto.java` | O altar, e o que altar, mercador e atril têm em comum |
| `Tela.java`, `TelaTarefas.java`, `TelaTag.java` | As telas |

- **Dados:** `titulos.json`, dentro do mundo. Mundo novo começa do zero. Grava a cada 30 segundos se algo mudou, e na hora ao entregar um item, fechar as runas ou desligar.
- **Conferência dos níveis:** a cada 5 segundos.
- **Tarefa nova:** uma entrada em `Caminho.java` e os textos nos dois arquivos de `data/titulos/lang`. O painel mostra sozinho.
- **Botão do inventário:** é o mod `botao-de-runas`, em `runas-mod`, que só o jogador instala. Sem ele, o `/runes` funciona igual.
- **Cuidado:** o mercador pede um nível mínimo em **todas** as tarefas. Criar ou dificultar uma tarefa também fecha trocas dele.
