const inteiro = new Intl.NumberFormat('pt-BR');
const umaCasa = new Intl.NumberFormat('pt-BR', { maximumFractionDigits: 1 });

export const DIMENSOES = { overworld: 'Overworld', the_nether: 'Nether', the_end: 'End' };

export const $ = id => document.getElementById(id);
export const existe = valor => valor != null;

export function el(tag, classe, ...filhos) {
  const novo = document.createElement(tag);
  if (classe) novo.className = classe;
  novo.append(...filhos.filter(existe));
  return novo;
}

export function svg(tag, atributos) {
  const novo = document.createElementNS('http://www.w3.org/2000/svg', tag);
  for (const nome in atributos) novo.setAttribute(nome, atributos[nome]);
  return novo;
}

export function tela(largura, altura) {
  const nova = document.createElement('canvas');
  nova.width = largura;
  nova.height = altura;
  nova.setAttribute('aria-hidden', 'true');
  return nova;
}

export const numero = valor => inteiro.format(valor);
export const redondo = valor => inteiro.format(Math.round(valor));
export const decimal = valor => umaCasa.format(valor);
export const porcento = valor => Math.round(valor) + '%';
export const milissegundos = valor => decimal(valor) + ' ms';
export const ou = (valor, formato) => existe(valor) ? formato(valor) : '–';

export function tamanho(bytes) {
  if (!existe(bytes)) return '–';
  if (bytes < 2 ** 30) return redondo(bytes / 2 ** 20) + ' MB';
  return decimal(bytes / 2 ** 30) + ' GB';
}

export const distancia = metros => metros < 1000 ? numero(metros) + ' m' : decimal(metros / 1000) + ' km';

export function duracao(segundos) {
  const total = Math.max(0, Math.round(segundos));
  const dias = Math.floor(total / 86400);
  const horas = Math.floor(total % 86400 / 3600);
  const minutos = Math.floor(total % 3600 / 60);
  if (dias) return `${dias}d ${horas}h`;
  if (horas) return `${horas}h ${String(minutos).padStart(2, '0')}`;
  return minutos + ' min';
}

const data = segundos => new Date(segundos * 1000);
const DIA_E_HORA = { day: '2-digit', month: '2-digit', hour: '2-digit', minute: '2-digit' };

export const hora = t => data(t).toLocaleTimeString('pt-BR', { hour: '2-digit', minute: '2-digit' });
export const horaComSegundos = t => data(t).toLocaleTimeString('pt-BR');
export const dia = t => data(t).toLocaleDateString('pt-BR', { day: 'numeric', month: 'long' });
export const diaEHora = t => data(t).toLocaleString('pt-BR', DIA_E_HORA);
export const quando = (t, agora) => agora - t < 86400 ? 'há ' + duracao(agora - t) : dia(t);

export async function busca(endereco, espera = 8000) {
  const resposta = await fetch(endereco, { signal: AbortSignal.timeout(espera) });
  if (!resposta.ok) throw Error(`${endereco}: ${resposta.status}`);
  return resposta;
}

export const buscaJson = async (endereco, espera) => (await busca(endereco, espera)).json();

export function fato(rotulo, valor, explicacao) {
  return el('div', 'fato', el('dt', '', rotulo, explicacao && el('small', '', explicacao)), el('dd', '', valor));
}

export function tabela(cabecalho, linhas) {
  const titulos = cabecalho.map(texto => el('th', '', texto));
  const corpo = linhas.map(linha => el('tr', '', ...linha.map(celula => el('td', '', celula))));
  return el('div', 'rola', el('table', '', el('thead', '', el('tr', '', ...titulos)), el('tbody', '', ...corpo)));
}

function trilho(parte, total) {
  const cheio = el('b');
  cheio.style.width = (total ? Math.min(100, 100 * parte / total) : 0) + '%';
  return el('i', 'trilho', cheio);
}

export const barra = (rotulo, valor, maior, texto) =>
  el('div', 'barra', el('span', '', rotulo), trilho(valor, maior), el('span', '', texto));

export function medida(rotulo, valor, total, texto, limite = 90) {
  const alta = existe(valor) && total && 100 * valor / total >= limite;
  const linha = el('p', '', el('span', '', rotulo), el('b', '', texto + (alta ? ', quase no limite' : '')));
  return el('div', alta ? 'medida alta' : 'medida', linha, trilho(valor || 0, total));
}

export function aoEscolher(grupo, acao) {
  grupo.addEventListener('click', evento => {
    const botao = evento.target.closest('button');
    if (!botao) return;
    for (const outro of grupo.children) outro.setAttribute('aria-pressed', outro == botao);
    acao(botao);
  });
}
