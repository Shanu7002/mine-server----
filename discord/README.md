# Avisos no Discord

O painel manda mensagens num canal por um **webhook**, um link que só serve para escrever nele. Não é um bot com conta: não lê o chat nem responde comando.

## Ligar

1. No Discord, em **Configurações do servidor > Integrações > Webhooks**, crie um webhook, escolha o canal e copie o link. Precisa da permissão de gerenciar webhooks.
2. No notebook, rode o comando abaixo, cole o link e aperte Enter:

```
read -rp "Link do webhook: " L && (umask 077; echo "$L" > ~/mine/mine-server/servidor/dados-painel/discord.txt)
```

Em alguns segundos o canal recebe "O painel do servidor vai avisar por aqui". Para desligar: `rm ~/mine/mine-server/servidor/dados-painel/discord.txt`

**Nunca ponha esse link no GitHub.** O repositório é público, e quem tem o link consegue escrever no canal. Se vazar, apague o webhook no Discord e crie outro.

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
| 👹 Chefe de evento | Quando aparece, com o lugar e o nível, e quando é derrotado ou vai embora |
| ⚠️ O servidor está travando | TPS abaixo de 15 por mais de um minuto. Avisa de novo quando volta ao normal |
| ⚠️ O backup falhou | Uma vez por backup |
| 🔄 Servidor atualizado, ⚠️ a atualização não deu certo | Quando chega um commit novo na `main` |
| 🧪 Teste | Quando começa e, no fim, o resumo |

O chat do jogo e as coordenadas dos jogadores não vão para o Discord. A do chefe vai.

Se o notebook ficar sem internet, os avisos esperam até 6 horas e chegam com o horário certo. Com ele desligado, nada é enviado.

## Mudar um aviso

Os textos estão em `avisos.py`, que o painel carrega. Depois de mudar, no notebook: `git -C ~/mine/mine-server pull && docker restart painel`
