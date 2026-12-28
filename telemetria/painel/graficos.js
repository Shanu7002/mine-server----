import { el, existe, svg } from './base.js';

const LARGURA = 1000;
const ALTURA = 150;

/** Corta a linha onde faltou medida, para o buraco aparecer no desenho. */
function trechos(pontos, coluna, furo) {
  const lista = [];
  let anterior = null;
  for (const ponto of pontos) {
    if (!existe(ponto[coluna])) {
      anterior = null;
      continue;
    }
    if (!anterior || ponto[0] - anterior[0] > furo) lista.push([]);
    lista.at(-1).push(ponto);
    anterior = ponto;
  }
  return lista;
}

/** Cria um gráfico e devolve a função que o atualiza com { pontos, inicio, fim, furo, rotuloDoFim }. */
export function criaGrafico(lugar, { coluna, nome, formato, minimo }, { relogio, semDado }) {
  const cursor = svg('line', { class: 'cursor', y1: 0, y2: ALTURA });
  const desenho = svg('svg', {
    viewBox: `0 0 ${LARGURA} ${ALTURA}`,
    preserveAspectRatio: 'none',
    'aria-hidden': 'true',
  });
  const maximo = el('span', 'maximo');
  const dica = el('div', 'dica');
  const quadro = el('div', 'quadro', desenho, maximo, dica);
  const comeco = el('span');
  const final = el('span');
  const caixa = el('div', 'grafico', el('h3', '', nome), quadro, el('div', 'eixo', comeco, final));
  quadro.tabIndex = 0;
  quadro.setAttribute('role', 'img');
  dica.hidden = true;
  lugar.append(caixa);

  let pontos = [];
  let inicio = 0;
  let fim = 1;
  let marcado = -1;
  const posicaoX = t => LARGURA * (t - inicio) / (fim - inicio);

  function marca(indice) {
    marcado = pontos[indice] ? indice : -1;
    dica.hidden = marcado < 0;
    cursor.style.visibility = marcado < 0 ? 'hidden' : 'visible';
    if (marcado < 0) return;
    const [t] = pontos[marcado];
    const valor = pontos[marcado][coluna];
    const x = posicaoX(t);
    cursor.setAttribute('x1', x);
    cursor.setAttribute('x2', x);
    dica.replaceChildren(el('b', '', existe(valor) ? formato(valor) : semDado), relogio(t));
    const centro = x / LARGURA * quadro.clientWidth - dica.offsetWidth / 2;
    dica.style.left = Math.max(0, Math.min(quadro.clientWidth - dica.offsetWidth, centro)) + 'px';
  }

  quadro.addEventListener('pointermove', evento => {
    const area = quadro.getBoundingClientRect();
    const t = inicio + (fim - inicio) * (evento.clientX - area.left) / area.width;
    let perto = -1;
    pontos.forEach((ponto, i) => {
      if (perto < 0 || Math.abs(ponto[0] - t) < Math.abs(pontos[perto][0] - t)) perto = i;
    });
    marca(perto);
  });
  quadro.addEventListener('pointerleave', () => marca(-1));
  quadro.addEventListener('blur', () => marca(-1));
  quadro.addEventListener('focus', () => {
    if (quadro.matches(':focus-visible')) marca(pontos.length - 1);
  });
  quadro.addEventListener('keydown', evento => {
    const passo = { ArrowLeft: -10, ArrowRight: 10 }[evento.key];
    if (!passo) return;
    evento.preventDefault();
    const atual = marcado < 0 ? pontos.length - 1 : marcado;
    marca(Math.max(0, Math.min(pontos.length - 1, atual + passo)));
  });

  return novo => {
    ({ pontos, inicio, fim } = novo);
    const valores = pontos.map(ponto => ponto[coluna]).filter(existe);
    const maior = Math.max(...valores);
    const teto = maior > minimo ? maior * 1.08 : minimo;
    const ponto = p => `${posicaoX(p[0]).toFixed(1)},${(ALTURA - ALTURA * p[coluna] / teto).toFixed(1)}`;
    const linhas = trechos(pontos, coluna, novo.furo).map(trecho => ({
      de: posicaoX(trecho[0][0]).toFixed(1),
      ate: posicaoX(trecho.at(-1)[0]).toFixed(1),
      caminho: trecho.map(ponto).join('L'),
    }));
    const area = linhas.map(({ de, ate, caminho }) => `M${de},${ALTURA}L${caminho}L${ate},${ALTURA}Z`).join('');
    const meio = svg('line', { class: 'meio', x1: 0, x2: LARGURA, y1: ALTURA / 2, y2: ALTURA / 2 });
    desenho.replaceChildren(
      meio,
      svg('path', { class: 'area', d: area }),
      svg('path', { class: 'linha', d: linhas.map(({ caminho }) => 'M' + caminho).join('') }),
      cursor,
    );
    maximo.textContent = formato(teto);
    comeco.textContent = relogio(inicio);
    final.textContent = novo.rotuloDoFim;
    const leitura = `último ${formato(valores.at(-1))}, máximo ${formato(maior)}`;
    quadro.setAttribute('aria-label', `${nome}: ${valores.length ? leitura : 'sem dados'}`);
    caixa.hidden = !valores.length;
    marca(marcado);
  };
}
