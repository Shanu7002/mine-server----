# Telemetria

O painel abre em `http://IP-DO-TAILSCALE:8080`, só para quem está no Tailscale ou na rede da casa. Não abra a porta 8080 no roteador. Guarda 24 horas de histórico e só lê o servidor, sem mandar comandos.

| Pasta | O que tem |
|---|---|
| `painel/` | A página (`index.html`) e o programa que junta os dados (`painel.py`) |
| `painel-mod/` | Código do mod que entrega o ping e o TPS e salva as estatísticas |
| `pc-mod/` | Código do mod opcional que mostra o PC de cada jogador |

Os `.jar` prontos ficam em `servidor/mods-proprios`. O `pc-do-jogador` também fica em `usuarios/telemetria`: ao trocar um, troque o outro.

## Fazer um teste

Na parte de jogadores, abra a aba **Teste**. Dê um nome, escolha todo mundo ou um jogador só e, se quiser, ponha os minutos. Sem minutos, ele roda até alguém apertar **Parar teste**. O painel mede a cada 5 segundos e guarda os 30 últimos testes para comparar. Não tem senha, então qualquer um do grupo pode começar ou parar um teste.

## PC dos jogadores

Só aparece o de quem [aceitou no instalador](../usuarios/README.md#telemetria-do-pc-opcional).

- Sem ser administrador, muitos PCs com Windows não mostram a temperatura do processador. A da placa de vídeo só aparece em NVIDIA.
- Guarda só a última medida, em `painel-pcs.json`, na pasta do servidor. Não há histórico.
