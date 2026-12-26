# Avisos no Discord

O painel manda mensagens num canal do Discord por um **webhook**: um link do próprio canal que só serve para escrever nele. Não é um bot com conta. Ele não lê o chat nem responde comando.

## Ligar

Antes, o servidor precisa estar atualizado pelo `instalar.sh` da pasta [servidor](../servidor/README.md).

1. No Discord, em **Configurações do servidor > Integrações > Webhooks**, crie um webhook, escolha o canal e copie o link. Precisa da permissão de gerenciar webhooks.
2. No notebook do servidor, rode o comando abaixo, cole o link e aperte Enter:

```
read -rp "Link do webhook: " L && (umask 077; echo "$L" > ~/mine-server/servidor/dados-painel/discord.txt)
```

Em alguns segundos aparece no canal: "O painel do servidor vai avisar por aqui". Não precisa reiniciar nada.

**Nunca ponha esse link no GitHub.** Este repositório é público, e quem tem o link consegue escrever no canal. O arquivo fica só no notebook, numa pasta que o Git ignora. Se o link vazar, apague o webhook no Discord e crie outro.

Para desligar os avisos: `rm ~/mine-server/servidor/dados-painel/discord.txt`

## O que ele avisa

| Aviso | Quando |
|---|---|
| ✅ Servidor ligado, 🛑 desligado | Ao abrir e ao fechar |
| 🚨 Servidor caiu ou travou sem aviso | Uns 30 segundos sem resposta, sem ninguém ter desligado |
| 🚨 Todo mundo caiu ao mesmo tempo | Dois ou mais jogadores, e ninguém sobrou, com o Minecraft ainda ligado |
| 🟢 Entrou, ⚪ saiu | Cada jogador |
| 🟠 Perdeu a conexão | Uns 45 segundos depois, para saber se foi só um ou todos |
| 💀 Morreu | Com a causa |
| 🏆 Conquistou | Só o que o jogo já anuncia no chat |
| ⚠️ O servidor está travando | TPS abaixo de 15 por mais de um minuto. Avisa de novo quando volta ao normal |
| ⚠️ O backup falhou | Uma vez por backup |
| 🧪 Teste | Quando começa e, no fim, o resumo |

O chat do jogo e as coordenadas não vão para o Discord.

## Limites

- Se o notebook desligar ou ficar sem internet, nada chega na hora, porque é ele quem manda. Sem internet, os avisos esperam até 6 horas e chegam com o horário certo.
- Com um jogador só, não dá para saber se caiu a internet dele ou a do servidor. Aparece só que ele perdeu a conexão.

## Onde fica no código

Em `avisos.py`, nesta pasta. O painel do servidor carrega esse arquivo, então não tem outro programa para ligar. Os textos estão em `evento_discord`, `vigia` e `aviso_teste`.

Depois de mudar algo aqui, no notebook: `git -C ~/mine-server pull && docker restart painel`
