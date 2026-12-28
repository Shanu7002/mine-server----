# Telemetria

O painel abre em `http://IP-DO-TAILSCALE:8080`, só para quem está no Tailscale ou na rede da casa. Não abra a porta 8080 no roteador. Guarda 24 horas de histórico e só lê o servidor, sem mandar comandos.

| Pasta | O que tem |
|---|---|
| `painel/` | O programa que junta os dados (`painel.py`) e a página: `index.html`, `estilo.css` e um `.js` para cada aba |
| `painel-mod/` | Código do mod que entrega o ping, o TPS e o lugar de cada um, desenha o mapa e salva as estatísticas |
| `pc-mod/` | Código do mod opcional que mostra o PC de cada jogador |

Os `.jar` prontos ficam em `servidor/mods-proprios`. O `pc-do-jogador` também fica em `usuarios/telemetria`: ao trocar um, troque o outro.

## Fazer um teste

Fica no fim da aba **Servidor**. Dê um nome, escolha todo mundo ou um jogador só e, se quiser, ponha os minutos. Sem minutos, ele roda até alguém apertar **Parar teste**. O painel mede a cada 5 segundos e guarda os 30 últimos testes para comparar. Não tem senha, então qualquer um do grupo pode começar ou parar um teste.

## Perfil do jogador

Na aba **Jogadores**, clique em alguém na lista. Mostra visitas, tarefas, estatísticas das 24 horas e do total, chunks explorados e o PC. As visitas e os chunks de cada um só contam a partir da instalação desta versão.

## Mapa

O mod desenha por onde os jogadores passam, uma cor por bloco, com o bioma. Fica em `painel-mapa`, dentro do mundo. Cada pedaço é refeito a cada 10 minutos com alguém perto. O que foi explorado antes aparece azul liso até alguém passar de novo.

Os losangos são as Waystones que algum jogador ativou ou colocou, com o nome e a cor da pedra de cada uma. Uma recém-ativada aparece quando o jogo salva, o que leva até 5 minutos. Os pontos marcados no minimapa ficam só no PC de cada jogador, então não aparecem aqui.

## Skins

Quem está jogando aparece com a skin que o SkinRestorer guardou na pasta do servidor. Conta original sem skin guardada usa a da Mojang. Quem não tem nenhuma aparece com um boneco inventado. Trocou com `/skin`, o painel muda em alguns segundos.

## Chat

Mostra ao vivo falas, comandos, conquistas, mortes, entradas e saídas, em inglês. Resposta de comando, como `Teleported Shanu to...`, só aparece aqui: no jogo, quem usou o comando vê o texto por um instante acima da barra de itens, e os outros ops não veem nada.

- O texto de `/msg`, `/tell` e `/w` não é gravado, porque o painel não tem senha. O resto dos comandos aparece inteiro.
- O registro fica em `painel-chat.jsonl`, na pasta do servidor. Com 5 MB, vira `painel-chat-antigo.jsonl` e começa outro. A página mostra as últimas 1.000 linhas.

## PC dos jogadores

Só aparece o de quem [aceitou no instalador](../usuarios/README.md#telemetria-do-pc-opcional).

- A temperatura do processador precisa do [medidor](../usuarios/README.md#temperatura-real), que é opcional. Sem ele, o painel só mostra o que o Windows contar, e a da placa de vídeo só em NVIDIA.
- Mede processador, memória, disco do jogo, placa de vídeo, FPS e se está na tomada, a cada 5 segundos.
- Quem tem a versão 1.0.0 precisa rodar o instalador de novo: o servidor não entende mais. A 1.1.0 funciona, mas pode mostrar a temperatura errada.
- Guarda só a última medida, em `painel-pcs.json`, na pasta do servidor. Não há histórico. O perfil lembra a última medida de cada um.
