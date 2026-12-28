import {
  $, DIMENSOES, barra, decimal, diaEHora, el, existe, fato, hora, medida, milissegundos, numero, ou, porcento,
  quando, redondo, tabela, tamanho,
} from './base.js';
import { criaGrafico } from './graficos.js';
import { nomeDoItem } from './nomes.js';

// Colunas do histórico: hora, jogando, tick, TPS, chunks, processador e memória do jogo.
const GRAFICOS = [
  { coluna: 1, nome: 'Jogadores', formato: numero, minimo: 4 },
  { coluna: 2, nome: 'Tempo por tick', formato: milissegundos, minimo: 50 },
  { coluna: 4, nome: 'Chunks abertos', formato: redondo, minimo: 100 },
  { coluna: 5, nome: 'Processador do notebook', formato: porcento, minimo: 100 },
].map(grafico => criaGrafico($('graficos'), grafico, { relogio: hora, semDado: 'Fora do ar' }));

const soma = objeto => objeto && Object.values(objeto).reduce((a, b) => a + b, 0);

function veredito(jogo) {
  if (!jogo.ligado) return 'Sem dados enquanto o servidor está fora do ar.';
  if (!existe(jogo.tick)) return 'O jogo não mandou os números. Veja se o Fabric Exporter está na pasta de mods.';
  if (jogo.tick < 40) return 'Rodando liso. Se alguém estiver travando, o problema é a internet ou o PC da pessoa.';
  if (jogo.tick < 50) return 'No limite. Mais gente explorando ao mesmo tempo pode começar a travar.';
  return 'Travando para todo mundo.';
}

function mostraBarras(lugar, contagens, nome) {
  const linhas = contagens.map(([chave, quantos]) =>
    barra(nome(chave), quantos, contagens[0][1], numero(quantos)));
  lugar.replaceChildren(...linhas.length ? linhas : [el('p', 'vazio', 'Sem dados agora.')]);
}

function mostraJogo(jogo) {
  $('veredito').textContent = veredito(jogo);
  const pior = existe(jogo.tick_max) ? `. Pior do último minuto: ${milissegundos(jogo.tick_max)}` : '';
  $('jogo').replaceChildren(
    fato('TPS', ou(jogo.tps, decimal), 'O máximo é 20. Abaixo disso, o jogo fica lento'),
    fato('Tempo por tick', ou(jogo.tick, milissegundos), 'Acima de 50 ms, trava' + pior),
    fato('Chunks abertos', ou(soma(jogo.chunks), numero), 'A área em volta de quem joga, uns 2.200 por pessoa'),
    fato('Entidades', ou(soma(jogo.entidades), numero), 'Mobs, animais e itens soltos no chão'),
    fato('Versão do Minecraft', ou(jogo.versao, String)),
  );
  const dimensoes = Object.entries(jogo.chunks || {}).sort((a, b) => b[1] - a[1]);
  mostraBarras($('chunks'), dimensoes, dimensao => DIMENSOES[dimensao] || dimensao);
  mostraBarras($('entidades'), jogo.tipos || [], nomeDoItem);
}

function energia(pc) {
  if (!existe(pc.tomada)) return '–';
  const fonte = pc.tomada ? 'Na tomada' : 'Na bateria';
  return existe(pc.bateria) ? `${fonte}, ${pc.bateria}%` : fonte;
}

function mostraNotebook({ jogo, pc, mundo }) {
  const usado = pc.disco_max - pc.disco_livre;
  const doMundo = existe(mundo) ? `${tamanho(mundo)}, ${decimal(100 * mundo / pc.disco_max)}% do disco` : '–';
  const carga = pc.bateria ?? (pc.tomada ? 100 : 0);
  $('notebook').replaceChildren(
    medida('Processador', pc.cpu, 100, ou(pc.cpu, porcento)),
    medida('Temperatura', pc.temp, 100, ou(pc.temp, valor => Math.round(valor) + ' °C')),
    medida('Memória do Minecraft', jogo.mem, jogo.mem_max, `${tamanho(jogo.mem)} de ${tamanho(jogo.mem_max)}`, 97),
    medida('Memória do notebook', pc.mem, pc.mem_max, `${tamanho(pc.mem)} de ${tamanho(pc.mem_max)}`, 95),
    medida('Disco', usado, pc.disco_max, `${tamanho(pc.disco_livre)} livres de ${tamanho(pc.disco_max)}`),
    medida('Tamanho do mundo', mundo, pc.disco_max, doMundo),
    medida('Energia', carga, 100, energia(pc), 101),
  );
}

function semBackup(registro, agora) {
  const automatico = registro
    ? `O automático rodou por último ${quando(registro.t, agora)} e escreveu: ${registro.texto}`
    : 'O automático das 5h nunca rodou neste notebook.';
  return `Não há nenhum arquivo na pasta backups-minecraft. ${automatico} Para fazer um agora, rode o backup.sh.`;
}

function mostraBackups({ backup, backup_log: registro, agora }) {
  if (!backup) {
    $('sobre-backups').textContent = semBackup(registro, agora);
    $('backups').replaceChildren();
    return;
  }
  const quantos = backup.guardados == 1 ? '1 guardado' : backup.guardados + ' guardados';
  $('sobre-backups').textContent = `${quantos}, ocupando ${tamanho(backup.ocupam)}, na pasta backups-minecraft. `
    + 'O automático é às 5h e guarda os 3 últimos. Os feitos à mão nunca são apagados.';
  const linhas = backup.lista.map(copia => {
    const boa = copia.ok && copia.la;
    const problema = copia.ok ? 'Não está mais na pasta' : 'Falhou';
    return [
      diaEHora(copia.t),
      copia.arquivo,
      copia.ok ? tamanho(copia.tamanho) : '–',
      boa ? 'Guardado' : el('b', 'ruim', problema),
    ];
  });
  $('backups').replaceChildren(tabela(['Quando', 'Arquivo', 'Tamanho', 'Situação'], linhas));
}

function porHora(historico) {
  const horas = new Map();
  for (const ponto of historico) {
    const chave = Math.floor(ponto[0] / 3600);
    if (!horas.has(chave)) horas.set(chave, []);
    horas.get(chave).push(ponto);
  }
  return [...horas].reverse();
}

function mostraHistorico(historico, agora) {
  const inicio = Math.min(historico[0]?.[0] ?? agora, agora - 3600);
  for (const atualiza of GRAFICOS) {
    atualiza({ pontos: historico, inicio, fim: agora, furo: 300, rotuloDoFim: 'agora' });
  }
  const valores = (pontos, coluna) => pontos.map(ponto => ponto[coluna]).filter(existe);
  const media = (pontos, coluna, formato) => {
    const lista = valores(pontos, coluna);
    return lista.length ? formato(lista.reduce((a, b) => a + b) / lista.length) : '–';
  };
  const linhas = porHora(historico).map(([chave, pontos]) => {
    const jogando = valores(pontos, 1);
    return [
      hora(chave * 3600),
      jogando.length ? numero(Math.max(...jogando)) : '–',
      media(pontos, 3, decimal),
      media(pontos, 2, milissegundos),
      media(pontos, 4, redondo),
      media(pontos, 5, porcento),
      media(pontos, 6, valor => decimal(valor) + ' GB'),
    ];
  });
  const cabecalho = ['Hora', 'Máx. de jogadores', 'TPS', 'Tick', 'Chunks', 'Processador', 'Memória do jogo'];
  $('hora-a-hora').replaceChildren(tabela(cabecalho, linhas));
}

export function mostraServidor(dados) {
  mostraJogo(dados.jogo);
  mostraNotebook(dados);
  mostraBackups(dados);
  mostraHistorico(dados.hist, dados.agora);
}
