import { $, aoEscolher, barra, distancia, duracao, el, numero } from './base.js';
import { progresso } from './tarefas.js';

const DISPUTAS = [
  ['andou', 'Quem mais andou', distancia],
  ['tempo', 'Mais tempo no servidor', duracao],
  ['quebrou', 'Mais blocos quebrados', numero],
  ['diamantes', 'Mais minérios de diamante', numero],
  ['mobs', 'Mais mobs mortos', numero],
  ['mortes', 'Quem mais morreu', numero],
];
let periodo = 'dia';
let dados = null;

function disputa([chave, titulo, formato]) {
  const placar = dados.jogadores
    .filter(jogador => jogador[periodo]?.[chave] > 0)
    .sort((a, b) => b[periodo][chave] - a[periodo][chave])
    .slice(0, 5);
  if (!placar.length) return null;
  const maior = placar[0][periodo][chave];
  const linhas = placar.map(jogador => {
    const valor = jogador[periodo][chave];
    return barra(jogador.nome, valor, maior, formato(valor));
  });
  return el('div', '', el('h3', '', titulo), ...linhas);
}

function linhaDaTarefa(tarefa, jogadores) {
  const celulas = jogadores.map(jogador => {
    const { nivel, texto, dica } = progresso(tarefa, jogador.tarefas);
    const celula = el('td', nivel ? 'com-nivel' : '', texto);
    celula.title = dica;
    return celula;
  });
  return el('tr', '', el('th', '', tarefa.nome, el('small', '', tarefa.tarefa)), ...celulas);
}

function mostraTarefas() {
  const soma = jogador => Object.values(jogador.tarefas.niveis).reduce((a, b) => a + b, 0);
  const jogadores = dados.jogadores.filter(jogador => jogador.tarefas).sort((a, b) => soma(b) - soma(a));
  const lugar = $('tarefas');
  if (!dados.tarefas.length || !jogadores.length) {
    lugar.replaceChildren(el('p', 'vazio', 'Aparecem aqui quando alguém começar a fazer.'));
    return;
  }
  const nomes = el('tr', '', el('th'), ...jogadores.map(jogador => el('th', '', jogador.nome)));
  const linhas = dados.tarefas.map(tarefa => linhaDaTarefa(tarefa, jogadores));
  lugar.replaceChildren(el('table', '', el('thead', '', nomes), el('tbody', '', ...linhas)));
}

function mostraDisputas() {
  const disputas = DISPUTAS.map(disputa).filter(Boolean);
  $('disputas').replaceChildren(...disputas.length ? disputas : [el('p', 'vazio', 'Ninguém jogou neste período.')]);
}

export function mostraRanking(novos) {
  dados = novos;
  mostraDisputas();
  mostraTarefas();
}

aoEscolher($('periodo'), botao => {
  periodo = botao.dataset.periodo;
  if (dados) mostraDisputas();
});
