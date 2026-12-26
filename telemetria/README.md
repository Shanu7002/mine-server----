# Telemetria do servidor

| Pasta | Para quê |
|---|---|
| `painel/` | A página da porta 8080 (`index.html`) e o programa que junta os dados (`painel.py`) |
| `painel-mod/` | Código do mod que entrega o ping e o TPS ao painel e salva as estatísticas |
| `pc-mod/` | Código do mod opcional que mostra o PC de cada jogador |

Quem sobe o painel é o `instalar.sh` da pasta [servidor](../servidor/README.md). Os `.jar` prontos ficam em `servidor/mods` e, para os jogadores, em `usuarios/telemetria`.

## Painel

Abre em `http://IP-DO-TAILSCALE:8080`, só para quem está no Tailscale ou na rede da casa. Não abra a porta 8080 no roteador. Guarda 24 horas de histórico e só lê o servidor, sem mandar comandos.

## Fazer um teste

Na parte de jogadores, abra a aba **Teste**. Dê um nome, escolha todo mundo ou um jogador só e, se quiser, ponha os minutos. Sem minutos, ele roda até alguém apertar **Parar teste**. O painel mede TPS, tick, ping, chunks, processador e memória a cada 5 segundos, e guarda os 30 últimos testes para comparar. O resto do painel continua funcionando igual. O painel não tem senha, então qualquer um do grupo pode começar ou parar um teste.

## Avisos no Discord

Entrada, saída, morte, conquista, servidor ligado ou caído, e o resumo dos testes. Veja a pasta [discord](../discord/README.md).

## Telemetria dos PCs

Opcional. O instalador dos jogadores pergunta a cada um, e só entra para quem responder S. O painel mostra, no cartão de quem está jogando: FPS, temperatura, uso do processador, da placa de vídeo e da memória, e o modelo do processador.

- Só mede com o jogo aberto e dentro deste servidor. Vai pela própria conexão do jogo.
- Sem ser administrador, muitos PCs com Windows não mostram a temperatura do processador. A da placa de vídeo só aparece em NVIDIA.
- Guarda só a última medida, em `painel-pcs.json`, na pasta do servidor. Não há histórico.

Código em `pc-mod`.
