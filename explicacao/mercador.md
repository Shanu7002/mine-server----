# Mercador

## Como funciona

Fica no lobby e vende itens raros por esmeralda. Clique nele com a **Runa de Comércio** no inventário ou no espaço de runas. Ela vem da tarefa Comerciante.

### Níveis

As sete abas estão abertas desde o começo. O que abre aos poucos são as trocas, que vão do nível I ao V. Cada nível pede duas coisas:

| Trocas do nível | Runa de Comércio | As 18 tarefas em pelo menos | Compras por dia de cada item |
|---|---|---|---|
| I | I | Nenhum nível | 16 |
| II | II | I | 12 |
| III | III | II | 8 |
| IV | IV | III | 4 |
| V | V | IV | 2 |

Ter a runa V com uma tarefa ainda no nível I libera só até as trocas do nível II.

O limite é de cada jogador e volta à meia-noite.

### A janela

- **Em cima:** as abas, com um ícone cada: Encantamentos, Mobilidade, Minérios, Comida, Armas e armaduras, Raridades e Coleção.
- **Logo abaixo:** o nome da aba à esquerda e quantas esmeraldas você tem à direita.
- **No meio:** três trocas por linha, no estilo do aldeão: preço, seta e item. As que você não pode comprar ficam apagadas, e passar o mouse mostra o motivo.
- **Embaixo, à direita:** o seu nível e a barra para o próximo. A barra é quantas das 18 tarefas já chegaram ao mínimo. Ela não conta a runa: passe o mouse para ver tudo o que falta.

### Preços

São 90 trocas, de 6 a 360 esmeraldas. Bloco de esmeralda vale 9, serve para pagar, e o troco volta. Acima de 64, o preço aparece em blocos.

Alguns exemplos:

| Item | Nível | Esmeraldas |
|---|---|---|
| Bolo | I | 6 |
| 4 diamantes | II | 24 |
| Livro de Remendo | III | 56 |
| Totem da Imortalidade | IV | 90 |
| Lingote de Netherita | IV | 162 |
| Élitros | V | 270 |
| Estrela do Nether | V | 288 |

A aba Coleção é toda do nível I: discos, cabeças e moldes de armadura.

## Comandos de op

- `/tasks merchant set`: põe o mercador onde você está
- `/tasks merchant unset`: tira

Ele não anda, não morre e vira para quem chega a até 8 blocos.

## Por dentro

São dois mods. O `titulos` decide tudo, no servidor. O `mercador` só desenha a janela, no PC do jogador, e vai no instalador: sem ele dá para jogar, mas não para comprar.

| Arquivo, em `servidor/mods-proprios` | Faz |
|---|---|
| `titulos-mod/Troca.java` | Abas, trocas, preços e o limite por dia (`POR_DIA`) |
| `titulos-mod/Mercador.java` | O personagem, o nível liberado (`MINIMO_NAS_TAREFAS`) e a compra |
| `mercador-mod/Loja.java` | O que o servidor e a janela mandam um para o outro |
| `mercador-mod/TelaMercador.java` | O desenho da janela |

- **Troca nova:** uma linha em `Troca.java`. Preço acima de 64 tem que ser múltiplo de 9, e cabem 18 trocas por aba.
- **Dados:** as compras do dia ficam em `titulos.json`, dentro do mundo.
- **Segurança:** o pedido vem do PC do jogador, então `Mercador.comprar` confere de novo distância, nível, limite e saldo. Não tire essa conferência.
- **Cuidado:** o servidor e o jogador usam o mesmo `.jar` do `mercador`, em `usuarios/mods`. Mudou `Loja.java`? Todos precisam rodar o instalador.
