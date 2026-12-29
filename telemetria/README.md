# Telemetria

O código do painel da porta 8080. O que cada aba mostra e como tudo se liga está em [explicacao/painel.md](../explicacao/painel.md).

| Pasta | O que tem |
|---|---|
| `painel/` | O programa que junta os dados (`painel.py`) e a página: `index.html`, `estilo.css` e um `.js` para cada aba |
| `painel-mod/` | Código do mod que entrega o ping, o TPS e o lugar de cada um, desenha o mapa e salva as estatísticas |
| `pc-mod/` | Código do mod opcional que mostra o PC de cada jogador |

Os `.jar` prontos ficam em `servidor/mods-proprios`.
