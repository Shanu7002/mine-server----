# Formigas

## Como funciona

É a piada das formigas que estragaram o PC do Quinco: se o PC dele esquenta, a culpa é delas. Uma barra mostra a temperatura para ele e para quem estiver a até 16 blocos.

| Temperatura | Barra | O que acontece |
|---|---|---|
| Abaixo de 60 °C | Verde | Nenhuma formiga |
| 60 °C | Amarela | Tem formiga rondando |
| 70 °C | Amarela | Aviso no chat de todos |
| 80 °C | Vermelha | Aviso no chat, na tela dele, e fumaça |
| 90 °C | Vermelha | Igual, com o formigueiro tomando conta |

Quando volta a esfriar, o chat avisa que elas foram embora.

A temperatura é sempre a medida no PC, a maior entre processador e placa de vídeo. Sem medida, a barra não aparece. Para medir, ele precisa [aceitar a telemetria](../usuarios/README.md#telemetria-do-pc-opcional) no instalador.

## Comandos de op

O mod reconhece o nick do Quinco. Para outra pessoa:

- `/tag NICK add formiga`: põe a barra. Também libera a tag Formiga no `/badge`
- `/tag NICK remove formiga`: tira

## Por dentro

- **Código:** `servidor/mods-proprios/formigas-mod/Formigas.java`. As temperaturas (`GRAUS`) e a distância (`PERTO`) ficam no começo.
- **Textos:** `data/formigas/lang`, no mesmo mod.
- A medida vem do mod `pc-do-jogador`, explicado no [painel](painel.md), e vale por 20 segundos.
- Só volta de fase com 4 graus a menos, e o mesmo aviso só se repete depois de 10 minutos, para não encher o chat.
