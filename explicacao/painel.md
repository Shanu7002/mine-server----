# Painel

## Como funciona

Abre em `http://IP-DO-TAILSCALE:8080`, só para quem está no Tailscale ou na rede da casa. Só lê o servidor, sem mandar comandos. Tem cinco abas:

### Jogadores

Clique em alguém na lista. Mostra visitas, tarefas, estatísticas das 24 horas e do total, chunks explorados e o PC. As visitas e os chunks só contam a partir da instalação do painel atual.

Quem está jogando aparece com a skin que está usando. Quem não tem nenhuma aparece com um boneco inventado.

**O PC** só aparece de quem [aceitou no instalador](../usuarios/README.md#telemetria-do-pc-opcional): processador, memória, disco, placa de vídeo, FPS, temperatura e se está na tomada. Não há histórico, só a última medida.

A temperatura do processador precisa do [medidor](../usuarios/README.md#temperatura-real). Sem ele, o painel só mostra o que o Windows contar, e a da placa de vídeo só em NVIDIA.

### Ranking

Quem mais andou, jogou, quebrou blocos, achou diamante, matou e morreu, nas últimas 24 horas ou desde o início. Embaixo, o nível de todos nas [tarefas](tarefas.md).

### Chat

Ao vivo e em inglês: falas, comandos, conquistas, mortes, entradas e saídas. O texto de `/msg`, `/tell` e `/w` não é gravado, porque o painel não tem senha. O resto dos comandos aparece inteiro.

Resposta de comando, como `Teleported Shanu to...`, só aparece aqui: no jogo, quem usou vê o texto por um instante acima da barra de itens, e os outros ops não veem nada.

### Mapa

Mostra por onde os jogadores passaram, uma cor por bloco, com o bioma. Cada pedaço é refeito a cada 10 minutos com alguém perto. O que foi explorado antes do mapa existir aparece azul liso até alguém passar de novo.

Os losangos são as Waystones que algum jogador ativou ou colocou, com o nome e a cor da pedra. Uma recém-ativada aparece quando o jogo salva, o que leva até 5 minutos. Os pontos do minimapa ficam só no PC de cada um, então não aparecem.

### Servidor

O desempenho do jogo agora e nas últimas 24 horas, o notebook e os backups.

**Teste de desempenho**, no fim da aba: dê um nome, escolha todo mundo ou um jogador e, se quiser, ponha os minutos. Sem minutos, roda até alguém apertar **Parar teste**. Qualquer um do grupo pode começar ou parar. Ficam guardados os 30 últimos, para comparar.

## Comandos de op

Nenhum. Para reiniciar o painel, no notebook: `docker restart painel`

**Não abra a porta 8080 no roteador.** O painel não tem senha.

## Por dentro

Os mods gravam arquivos na pasta do servidor. O `painel.py` lê esses arquivos, junta com o log e o mundo, e entrega à página.

| Em `telemetria` | Faz |
|---|---|
| `painel-mod/Painel.java` | Ping, TPS e lugar de cada um, a cada 5 segundos, em `painel-jogadores.json` |
| `painel-mod/Mapa.java` | Desenha o mapa, um pedaço por tick, em `painel-mapa`, dentro do mundo |
| `painel-mod/Chat.java` | O chat, em `painel-chat.jsonl` |
| `pc-mod/Cliente.java`, `Sensores.java` | Mede o PC a cada 5 segundos, no PC do jogador |
| `pc-mod/Servidor.java` | Recebe as medidas e grava em `painel-pcs.json` |
| `painel/painel.py` | Junta tudo e serve a página |
| `painel/index.html`, `estilo.css` | A página e a aparência |
| `painel/*.js` | Um arquivo para cada aba. `teste.js`, `tarefas.js`, `skins.js`, `graficos.js`, `nomes.js` e `base.js` servem às abas |

- **Chat:** com 5 MB, vira `painel-chat-antigo.jsonl` e começa outro. A página mostra as últimas 1.000 linhas.
- **Dados do painel:** histórico, visitas e testes ficam em `servidor/dados-painel`, só no notebook.
- **Discord:** o painel também manda os [avisos](../discord/README.md).
- **Cuidado:** o `.jar` do `pc-do-jogador` fica em `servidor/mods-proprios` e em `usuarios/telemetria`. Ao trocar um, troque o outro.
- **Versões antigas:** quem tem o `pc-do-jogador` 1.0.0 precisa rodar o instalador de novo, porque o servidor não entende mais. A 1.1.0 funciona, mas pode mostrar a temperatura errada.
