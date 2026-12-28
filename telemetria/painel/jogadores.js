import {
  $, DIMENSOES, barra, buscaJson, decimal, diaEHora, distancia, duracao, el, existe, fato, medida, numero, ou,
  quando, tabela,
} from './base.js';
import { nomeDoItem } from './nomes.js';
import { retrato, rosto } from './skins.js';
import { progresso } from './tarefas.js';

const ESTATISTICAS = [
  ['tempo', 'Tempo jogado', duracao],
  ['andou', 'Distância', distancia],
  ['correu', 'Correndo', distancia],
  ['nadou', 'Nadando', distancia],
  ['voou', 'De élitro', distancia],
  ['montou', 'Montado', distancia],
  ['pulos', 'Pulos', numero],
  ['quebrou', 'Blocos quebrados', numero],
  ['diamantes', 'Minérios de diamante', numero],
  ['pegou', 'Itens coletados', numero],
  ['fabricou', 'Itens fabricados', numero],
  ['mobs', 'Mobs mortos', numero],
  ['matou_jogador', 'Jogadores mortos', numero],
  ['mortes', 'Mortes', numero],
  ['bateu', 'Dano causado', numero],
  ['apanhou', 'Dano levado', numero],
  ['criou', 'Animais criados', numero],
  ['pescou', 'Pescas', numero],
  ['encantou', 'Encantamentos', numero],
  ['negociou', 'Trocas com aldeões', numero],
  ['dormiu', 'Noites dormidas', numero],
  ['baus', 'Baús abertos', numero],
];
const LISTAS = [
  ['minerou', 'Blocos que mais quebrou'],
  ['matou', 'O que mais matou'],
  ['fabricou', 'O que mais fabricou'],
  ['usou', 'O que mais usou'],
  ['morreu', 'O que mais matou esta pessoa'],
];
let dados = null;
let escolhido = null;
let ficha = null;
let proximaBusca = 0;

const parte = (titulo, ...filhos) => el('section', '', el('h2', '', titulo), ...filhos);
const metades = lista => [lista.slice(0, Math.ceil(lista.length / 2)), lista.slice(Math.ceil(lista.length / 2))];
const soma = objeto => Object.values(objeto).reduce((a, b) => a + b, 0);

function situacao(jogador) {
  if (jogador.online) return 'Jogando há ' + duracao(dados.agora - jogador.desde);
  return jogador.visto ? 'Saiu ' + quando(jogador.visto, dados.agora) : 'Fora do servidor';
}

function sinal(ping) {
  const barras = [150, 300, 600, 1000].filter(limite => ping >= limite).length;
  const icone = el('i', 'sinal');
  icone.style.setProperty('--barras', existe(ping) ? 5 - barras : 0);
  icone.title = existe(ping) ? ping + ' ms' : 'Medindo o ping';
  return icone;
}

function mostraLista() {
  const lista = $('lista');
  const emFoco = lista.contains(document.activeElement) && document.activeElement.dataset.nome;
  lista.replaceChildren(...dados.jogadores.map(jogador => {
    const texto = el('span', '', el('b', '', jogador.nome), el('small', '', situacao(jogador)));
    const botao = el('button', jogador.online ? '' : 'fora-do-ar', rosto(jogador), texto);
    if (jogador.online) botao.append(sinal(jogador.ping));
    botao.type = 'button';
    botao.dataset.nome = jogador.nome;
    botao.setAttribute('aria-pressed', jogador.nome == escolhido);
    return botao;
  }));
  if (emFoco) lista.querySelector(`[data-nome="${emFoco}"]`)?.focus({ preventScroll: true });
}

function resumo(jogador) {
  const linhas = [];
  if (jogador.online) linhas.push(fato('Ping', ou(jogador.ping, valor => valor + ' ms'), 'Até 100 ms é bom'));
  if (jogador.onde) {
    const [dimensao, x, , z] = jogador.onde;
    linhas.push(fato('Onde está', `${DIMENSOES[dimensao] || dimensao}, X ${x}, Z ${z}`));
  }
  if (ficha) {
    const andou = soma(ficha.chunks);
    const todos = soma(ficha.chunks_todos);
    const desde = ficha.conta_desde ? ', contando desde ' + diaEHora(ficha.conta_desde).slice(0, 5) : '';
    const porcao = todos ? decimal(100 * andou / todos) + '% do mapa do servidor' + desde : null;
    linhas.push(fato('Chunks explorados', numero(andou), porcao));
    linhas.push(fato('Primeira vez no servidor', ou(ficha.primeira, diaEHora)));
  }
  return el('dl', 'fatos', ...linhas);
}

function topo(jogador) {
  const nome = el('div', '', el('h1', '', jogador.nome), el('p', '', situacao(jogador)));
  return el('div', 'topo-do-perfil', el('div', 'espelho', retrato(jogador)), el('div', '', nome, resumo(jogador)));
}

function estatisticas(jogador) {
  const linha = ([chave, nome, formato]) =>
    [nome, ou(jogador.dia?.[chave], formato), ou(jogador.total?.[chave], formato)];
  const tabelas = metades(ESTATISTICAS).map(grupo => tabela(['', '24 horas', 'Total'], grupo.map(linha)));
  return parte('Estatísticas', el('div', 'duas', ...tabelas));
}

function linhaDeTarefa(tarefa, jogador) {
  const { nivel, parte: porcao, texto, dica } = progresso(tarefa, jogador.tarefas);
  const niveis = [0, 1, 2, 3, 4].map(i => {
    const pedaco = el('b');
    pedaco.style.setProperty('--cheio', i < nivel ? '100%' : i == nivel ? porcao + '%' : '0%');
    return pedaco;
  });
  const linha = el('div', 'barra', el('span', '', tarefa.nome), el('i', 'niveis', ...niveis), el('span', '', texto));
  linha.title = dica;
  return linha;
}

function tarefas(jogador) {
  if (!jogador.tarefas || !dados.tarefas.length) return parte('Tarefas', el('p', 'vazio', 'Nenhuma começada ainda.'));
  const colunas = metades(dados.tarefas).map(grupo => el('div', '', ...grupo.map(t => linhaDeTarefa(t, jogador))));
  return parte('Tarefas', el('div', 'duas', ...colunas));
}

function maisFeitos() {
  const listas = LISTAS.filter(([chave]) => ficha[chave].length).map(([chave, titulo]) => {
    const maior = ficha[chave][0][1];
    const linhas = ficha[chave].map(([item, vezes]) => barra(nomeDoItem(item), vezes, maior, numero(vezes)));
    return el('div', '', el('h3', '', titulo), ...linhas);
  });
  return listas.length ? parte('O que mais fez', el('div', 'duas', ...listas)) : null;
}

function visitas(jogador) {
  const linhas = ficha.sessoes.slice(0, 6).map(([entrou, saiu], i) => {
    const agora = i == 0 && jogador.online;
    return [diaEHora(entrou), agora ? 'Ainda jogando' : diaEHora(saiu), duracao(saiu - entrou)];
  });
  return linhas.length ? parte('Últimas visitas', tabela(['Entrou', 'Saiu', 'Ficou'], linhas)) : null;
}

/** O PC manda -1 no que não consegue medir. */
function computador(jogador) {
  const pc = ficha.maquina || jogador.maquina;
  if (!pc) {
    const comoLigar = 'Não compartilhado. Para mostrar, rode o instalador e responda S na telemetria.';
    return parte('PC', el('p', 'vazio', comoLigar));
  }
  const mede = valor => existe(valor) && valor >= 0;
  const gigas = megas => decimal(megas / 1024) + ' GB';
  const uso = (nome, valor, total, texto, limite) => mede(valor) ? medida(nome, valor, total, texto(), limite) : null;
  const energia = [
    pc.tomada == 1 ? 'Na tomada' : pc.tomada == 0 ? 'Na bateria' : null,
    mede(pc.bateria) ? pc.bateria + '%' : null,
  ].filter(Boolean).join(', ');
  const medidas = [
    uso('Processador', pc.cpu, 100, () => pc.cpu + '%'),
    uso('Temperatura do processador', pc.tcpu, 100, () => pc.tcpu + ' °C'),
    uso('Placa de vídeo', pc.gpu, 100, () => pc.gpu + '%', 101),
    uso('Temperatura da placa de vídeo', pc.tgpu, 100, () => pc.tgpu + ' °C'),
    uso('Memória', pc.mem, pc.memt, () => `${gigas(pc.mem)} de ${gigas(pc.memt)}`, 95),
    uso('Disco do jogo', pc.disco, pc.discot,
      () => `${numero(pc.discot - pc.disco)} GB livres de ${numero(pc.discot)} GB`, 95),
    uso('FPS no jogo', pc.fps, 240, () => numero(pc.fps), 101),
    energia ? medida('Energia', mede(pc.bateria) ? pc.bateria : 100, 100, energia, 101) : null,
  ].filter(Boolean);
  const medido = dados.agora - pc.t < 30 ? 'Medido agora' : 'Medido ' + quando(pc.t, dados.agora);
  const modelo = pc.nome || 'Processador não identificado';
  return parte('PC', el('p', 'nota', `${modelo}. ${medido}.`), el('div', 'duas', ...medidas));
}

function mostraPerfil() {
  const jogador = dados.jogadores.find(j => j.nome == escolhido);
  if (!jogador) {
    $('perfil').replaceChildren(el('p', 'vazio', 'Ninguém entrou no servidor ainda.'));
    return;
  }
  const daFicha = ficha ? [maisFeitos(), visitas(jogador), computador(jogador)] : [];
  const partes = [topo(jogador), estatisticas(jogador), tarefas(jogador), ...daFicha];
  $('perfil').replaceChildren(...partes.filter(Boolean));
}

export async function buscaFicha() {
  clearTimeout(proximaBusca);
  const nome = escolhido;
  if (nome && !document.hidden && !$('jogadores').hidden) {
    try {
      const nova = await buscaJson('/api/jogador/' + nome);
      if (nome != escolhido) return;
      ficha = nova;
      mostraPerfil();
    } catch (erro) {
      console.error(erro);
    }
  }
  proximaBusca = setTimeout(buscaFicha, 10000);
}

function escolhe(nome) {
  escolhido = nome;
  ficha = null;
  buscaFicha();
}

export function mostraJogadores(novos) {
  dados = novos;
  if (!escolhido && dados.jogadores.length) escolhe(dados.jogadores[0].nome);
  mostraLista();
  mostraPerfil();
}

$('lista').addEventListener('click', evento => {
  const botao = evento.target.closest('button');
  if (!botao) return;
  escolhe(botao.dataset.nome);
  mostraLista();
  mostraPerfil();
  if (matchMedia('(max-width: 860px)').matches) $('perfil').scrollIntoView();
});
