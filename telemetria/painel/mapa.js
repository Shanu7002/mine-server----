import { $, DIMENSOES, aoEscolher, busca, buscaJson, decimal, el, fato, numero, tela } from './base.js';
import { nomeDoBioma } from './nomes.js';
import { corpo, rosto } from './skins.js';

// O servidor desenha folhas de 512 por 512 blocos, uma cor por bloco. É o mesmo tamanho de uma região, 32 por 32 chunks.
const FOLHA = 512;
const FOLHAS_INTEIRAS = 48;
const ZOOM_MINIMO = 0.02;
const ZOOM_MAXIMO = 16;
const FUNDO = '#0d1533e6';
const FONTE = 'px Figtree, sans-serif';
// Cor média da textura de cada waystone.
const CORES_DAS_WAYSTONES = {
  andesite: '#858786',
  mossy_andesite: '#4a683e',
  sandstone: '#ddd2a5',
  deepslate: '#484848',
  blackstone: '#282227',
  end_stone: '#dae0a2',
  red_nether_bricks: '#450608',
  purpur: '#aa7eaa',
  prismarine: '#63aca0',
  mud_bricks: '#87664e',
};

const quadro = $('desenho-do-mapa');
const pincel = quadro.getContext('2d');
const vistas = {};
const folhas = new Map();
const lisas = new Map();
const fila = [];
const dedos = new Map();
let regioes = {};
let versoes = {};
let waystones = {};
let cores = [];
let jogadores = [];
let dimensao = 'overworld';
let pronto = false;
let baixando = 0;
let mouse = null;
let desenhoMarcado = 0;
let buscas = 0;

const aqui = () => jogadores.filter(jogador => jogador.online && jogador.onde?.[0] == dimensao);

/** Cada região vem como 256 dígitos hexadecimais: um bit por chunk, do último para o primeiro. */
function chunksVisitados(texto) {
  const lista = [];
  const digitos = texto.padStart(256, '0');
  for (let i = 0; i < 256; i++) {
    const valor = parseInt(digitos[255 - i], 16);
    for (let bit = 0; bit < 4; bit++) {
      if (valor >> bit & 1) lista.push(i * 4 + bit);
    }
  }
  return lista;
}

const regioesVisitadas = () => Object.entries(regioes[dimensao] || {})
  .filter(([, [visitados]]) => visitados != '0')
  .map(([lugar, [visitados]]) => [...lugar.split(',').map(Number), visitados]);

const folhasDaqui = () => Object.entries(versoes[dimensao] || {})
  .map(([lugar, versao]) => [...lugar.split('.').map(Number), versao, `${dimensao}/${lugar}`]);

function limites() {
  const lugares = [...regioesVisitadas(), ...folhasDaqui()];
  if (!lugares.length) return null;
  const xs = lugares.map(([x]) => x * FOLHA);
  const zs = lugares.map(([, z]) => z * FOLHA);
  return { x0: Math.min(...xs), z0: Math.min(...zs), x1: Math.max(...xs) + FOLHA, z1: Math.max(...zs) + FOLHA };
}

function verTudo() {
  const area = limites();
  if (!area) {
    vistas[dimensao] = { x: 0, z: 0, zoom: 1 };
    return;
  }
  const { x0, z0, x1, z1 } = area;
  const cabe = 0.94 * Math.min(quadro.clientWidth / (x1 - x0), quadro.clientHeight / (z1 - z0));
  vistas[dimensao] = { x: (x0 + x1) / 2, z: (z0 + z1) / 2, zoom: Math.min(2, Math.max(ZOOM_MINIMO, cabe)) };
}

function comecaVista() {
  const jogador = aqui()[0];
  if (!jogador) {
    verTudo();
    return;
  }
  const [, x, , z] = jogador.onde;
  const desenhado = versoes[dimensao]?.[`${x >> 9}.${z >> 9}`];
  if (desenhado) vistas[dimensao] = { x, z, zoom: 1 };
  else verTudo();
}

function abreFolha(bytes) {
  const lista = new Uint8Array(bytes);
  const numeros = new DataView(bytes);
  const nomes = [];
  let posicao = 1;
  for (let i = 0; i < lista[0]; i++) {
    const letras = numeros.getUint16(posicao);
    posicao += 2;
    nomes.push(new TextDecoder().decode(lista.subarray(posicao, posicao + letras)));
    posicao += letras;
  }
  const biomas = lista.slice(posicao, posicao + 128 * 128);
  posicao += 128 * 128;

  const imagem = new ImageData(FOLHA, FOLHA);
  const pontos = new Uint32Array(imagem.data.buffer);
  for (let i = 0; i < FOLHA * FOLHA; i++) {
    const indice = lista[posicao + i];
    if (indice < 4) continue;
    const cor = cores[indice];
    pontos[i] = 0xff000000 | (cor & 255) << 16 | cor & 0xff00 | cor >> 16;
  }
  const inteira = tela(FOLHA, FOLHA);
  inteira.getContext('2d').putImageData(imagem, 0, 0);
  const pequena = tela(128, 128);
  pequena.getContext('2d').drawImage(inteira, 0, 0, 128, 128);
  return { nomes, biomas, inteira, pequena };
}

/** As folhas inteiras pesam 1 MB cada uma, então só as últimas usadas ficam na memória. */
function soltaAntigas() {
  const inteiras = [...folhas.values()].filter(folha => folha.inteira);
  for (const folha of inteiras.slice(0, -FOLHAS_INTEIRAS)) folha.inteira = null;
}

async function baixaProxima() {
  if (baixando >= 4 || !fila.length) return;
  const { chave, folha, versao, inteira } = fila.pop();
  baixando++;
  try {
    const resposta = await busca('/api/folha/' + chave, 15000);
    const aberta = resposta.body.pipeThrough(new DecompressionStream('gzip'));
    Object.assign(folha, abreFolha(await new Response(aberta).arrayBuffer()));
    if (!inteira) folha.inteira = null;
    soltaAntigas();
  } catch (erro) {
    console.error(erro);
  }
  folha.versao = versao;
  folha.pedida = false;
  baixando--;
  marcaDesenho();
  baixaProxima();
}

function pedeFolha(chave, versao, inteira) {
  const folha = folhas.get(chave) || {};
  folhas.set(chave, folha);
  if (folha.pedida) return;
  folha.pedida = true;
  fila.push({ chave, folha, versao, inteira });
  baixaProxima();
}

/** Região explorada antes de existir desenho: um quadrado azul por chunk. */
function regiaoLisa(chave, visitados) {
  const guardada = lisas.get(chave);
  if (guardada?.visitados == visitados) return guardada.imagem;
  const imagem = tela(32, 32);
  const tinta = imagem.getContext('2d');
  tinta.fillStyle = '#31437f';
  for (const chunk of chunksVisitados(visitados)) tinta.fillRect(chunk % 32, chunk >> 5, 1, 1);
  lisas.set(chave, { visitados, imagem });
  return imagem;
}

function marcaDesenho() {
  desenhoMarcado ||= requestAnimationFrame(() => {
    desenhoMarcado = 0;
    desenha();
  });
}

function etiqueta(texto, x, y, escala, peso) {
  pincel.font = `${peso} ${13 * escala}${FONTE}`;
  pincel.textAlign = 'center';
  const largura = pincel.measureText(texto).width + 12 * escala;
  pincel.fillStyle = FUNDO;
  pincel.fillRect(x - largura / 2, y, largura, 20 * escala);
  pincel.fillStyle = '#fff';
  pincel.fillText(texto, x, y + 14.5 * escala);
}

function desenhaChao(vista, escala, emX, emZ) {
  const meiaLargura = quadro.clientWidth / 2 / vista.zoom;
  const meiaAltura = quadro.clientHeight / 2 / vista.zoom;
  const aparece = (x, z) => (x + 1) * FOLHA > vista.x - meiaLargura && x * FOLHA < vista.x + meiaLargura
    && (z + 1) * FOLHA > vista.z - meiaAltura && z * FOLHA < vista.z + meiaAltura;
  const cola = (imagem, x, z) => {
    const esquerda = emX(x * FOLHA);
    const cima = emZ(z * FOLHA);
    pincel.drawImage(imagem, esquerda, cima, emX((x + 1) * FOLHA) - esquerda, emZ((z + 1) * FOLHA) - cima);
  };

  pincel.imageSmoothingEnabled = false;
  for (const [x, z, visitados] of regioesVisitadas()) {
    if (aparece(x, z)) cola(regiaoLisa(`${dimensao}/${x}.${z}`, visitados), x, z);
  }

  pincel.imageSmoothingEnabled = vista.zoom * escala < 1;
  const dePerto = vista.zoom * escala > 0.3;
  for (const [x, z, versao, chave] of folhasDaqui()) {
    if (!aparece(x, z)) continue;
    const folha = folhas.get(chave);
    const faltaInteira = dePerto && folha?.pequena && !folha.inteira;
    if (folha?.versao != versao || faltaInteira) pedeFolha(chave, versao, dePerto);
    if (!folha?.pequena) continue;
    const usaInteira = dePerto && folha.inteira;
    if (usaInteira) {
      folhas.delete(chave);
      folhas.set(chave, folha);
    }
    cola(usaInteira ? folha.inteira : folha.pequena, x, z);
  }
}

function desenhaCentro(escala, emX, emZ) {
  const x = emX(0);
  const z = emZ(0);
  const braco = 7 * escala;
  pincel.fillStyle = '#fff';
  pincel.fillRect(x - braco, z - escala, 2 * braco, 2 * escala);
  pincel.fillRect(x - escala, z - braco, 2 * escala, 2 * braco);
}

function desenhaRegua(vista, escala) {
  const passos = [10, 25, 50, 100, 250, 500, 1000, 2500, 5000, 10000];
  const blocos = passos.find(passo => passo * vista.zoom >= 70) || 25000;
  const largura = blocos * vista.zoom * escala;
  const x = quadro.width - 12 * escala - largura;
  const y = quadro.height - 16 * escala;
  pincel.fillStyle = FUNDO;
  pincel.fillRect(x - 10 * escala, y - 28 * escala, largura + 20 * escala, 40 * escala);
  pincel.fillStyle = '#fff';
  pincel.fillRect(x, y, largura, 3 * escala);
  pincel.font = `600 ${14 * escala}${FONTE}`;
  pincel.textAlign = 'center';
  pincel.fillText(numero(blocos) + ' blocos', x + largura / 2, y - 8 * escala, largura + 16 * escala);
}

function desenhaWaystones(vista, escala, emX, emZ) {
  const margem = 99 * escala;
  const lado = 7 * escala;
  const borda = 2 * escala;
  for (const [nome, blocoX, , blocoZ, material] of waystones[dimensao] || []) {
    const x = emX(blocoX);
    const z = emZ(blocoZ);
    if (x < -margem || z < -margem || x > quadro.width + margem || z > quadro.height + margem) continue;
    pincel.save();
    pincel.translate(x, z);
    pincel.rotate(Math.PI / 4);
    pincel.fillStyle = '#fff';
    pincel.fillRect(-lado, -lado, 2 * lado, 2 * lado);
    pincel.fillStyle = CORES_DAS_WAYSTONES[material] || CORES_DAS_WAYSTONES.andesite;
    pincel.fillRect(borda - lado, borda - lado, 2 * (lado - borda), 2 * (lado - borda));
    pincel.restore();
    if (vista.zoom >= 0.25) etiqueta(nome || 'Waystone', x, z + 12 * escala, escala, 600);
  }
}

function desenhaJogadores(escala, emX, emZ) {
  const lado = 13 * escala;
  const borda = 2 * escala;
  pincel.imageSmoothingEnabled = false;
  for (const jogador of aqui()) {
    const x = emX(jogador.onde[1]);
    const z = emZ(jogador.onde[3]);
    pincel.fillStyle = '#fff';
    pincel.fillRect(x - lado - borda, z - lado - borda, 2 * (lado + borda), 2 * (lado + borda));
    pincel.drawImage(corpo(jogador), 4, 0, 8, 8, x - lado, z - lado, 2 * lado, 2 * lado);
    etiqueta(jogador.nome, x, z + lado + 4 * escala, escala, 700);
  }
}

function desenha() {
  if (!pronto || !quadro.clientWidth) return;
  const escala = Math.min(2, devicePixelRatio || 1);
  const largura = Math.round(quadro.clientWidth * escala);
  const altura = Math.round(quadro.clientHeight * escala);
  if (quadro.width != largura || quadro.height != altura) {
    quadro.width = largura;
    quadro.height = altura;
  }
  if (!vistas[dimensao]) comecaVista();
  const vista = vistas[dimensao];
  const emX = x => Math.round((x - vista.x) * vista.zoom * escala + largura / 2);
  const emZ = z => Math.round((z - vista.z) * vista.zoom * escala + altura / 2);
  pincel.clearRect(0, 0, largura, altura);
  desenhaChao(vista, escala, emX, emZ);
  desenhaCentro(escala, emX, emZ);
  desenhaRegua(vista, escala);
  desenhaWaystones(vista, escala, emX, emZ);
  desenhaJogadores(escala, emX, emZ);
  mostraPosicao();
}

function mostraPosicao() {
  const vista = vistas[dimensao];
  if (!vista) return;
  const [desvioX, desvioZ] = mouse
    ? [mouse[0] - quadro.clientWidth / 2, mouse[1] - quadro.clientHeight / 2]
    : [0, 0];
  const x = Math.floor(vista.x + desvioX / vista.zoom);
  const z = Math.floor(vista.z + desvioZ / vista.zoom);
  const folha = folhas.get(`${dimensao}/${x >> 9}.${z >> 9}`);
  const indice = folha?.biomas?.[((z & 511) >> 2) * 128 + ((x & 511) >> 2)];
  const bioma = indice ? ', ' + nomeDoBioma(folha.nomes[indice - 1]) : '';
  $('posicao').textContent = `${mouse ? '' : 'Centro: '}X ${numero(x)}, Z ${numero(z)}${bioma}`;
}

function aproxima(vezes, x = quadro.clientWidth / 2, y = quadro.clientHeight / 2) {
  const vista = vistas[dimensao];
  if (!vista) return;
  const zoom = Math.min(ZOOM_MAXIMO, Math.max(ZOOM_MINIMO, vista.zoom * vezes));
  const desvioX = x - quadro.clientWidth / 2;
  const desvioY = y - quadro.clientHeight / 2;
  vista.x += desvioX / vista.zoom - desvioX / zoom;
  vista.z += desvioY / vista.zoom - desvioY / zoom;
  vista.zoom = zoom;
  marcaDesenho();
}

function mostraNumeros() {
  let chunks = 0;
  let longe = 0;
  for (const [x, z, visitados] of regioesVisitadas()) {
    for (const chunk of chunksVisitados(visitados)) {
      const blocoX = (x * 32 + chunk % 32 + 0.5) * 16;
      const blocoZ = (z * 32 + (chunk >> 5) + 0.5) * 16;
      chunks++;
      longe = Math.max(longe, Math.hypot(blocoX, blocoZ));
    }
  }
  const area = limites();
  const tamanho = area ? `${numero(area.x1 - area.x0)} × ${numero(area.z1 - area.z0)} blocos` : '–';
  $('mapa-vazio').hidden = !!area;
  $('mapa-vazio').textContent = `Ninguém foi ao ${DIMENSOES[dimensao]} ainda.`;
  $('numeros-do-mapa').replaceChildren(
    fato('Área explorada', decimal(chunks * 256 / 1e6) + ' km²', numero(chunks) + ' chunks'),
    fato('Tamanho do mapa', tamanho, 'De ponta a ponta'),
    fato('Ponto mais longe', numero(Math.round(longe)) + ' blocos', 'A partir do centro do mundo'),
    fato('Waystones', numero((waystones[dimensao] || []).length), 'As que alguém ativou ou colocou'),
  );
}

function mostraQuemEsta() {
  for (const botao of $('dimensoes').children) {
    const quantos = jogadores.filter(jogador => jogador.online && jogador.onde?.[0] == botao.dataset.dimensao).length;
    botao.textContent = DIMENSOES[botao.dataset.dimensao] + (quantos ? ` (${quantos})` : '');
  }
  $('ir-ate').replaceChildren(...aqui().map(jogador => {
    const botao = el('button', '', rosto(jogador), 'Ir até ' + jogador.nome);
    botao.type = 'button';
    botao.dataset.nome = jogador.nome;
    return botao;
  }));
}

export function mostraMapa(dados) {
  jogadores = dados.jogadores;
  if (!pronto) return;
  mostraQuemEsta();
  marcaDesenho();
}

async function buscaMapa() {
  try {
    const desenhado = await buscaJson('/api/folhas', 15000);
    cores = desenhado.cores;
    versoes = desenhado.folhas;
    waystones = desenhado.waystones || {};
    if (buscas++ % 6 == 0) regioes = await buscaJson('/api/mapa', 15000);
    pronto = true;
    mostraNumeros();
    mostraQuemEsta();
    marcaDesenho();
  } catch (erro) {
    console.error(erro);
  }
  setTimeout(buscaMapa, document.hidden ? 60000 : 10000);
}

function arrasta(evento) {
  const antes = dedos.get(evento.pointerId);
  const agora = [evento.offsetX, evento.offsetY];
  const vista = vistas[dimensao];
  if (evento.pointerType != 'touch') {
    mouse = agora;
    mostraPosicao();
  }
  if (!antes || !vista) return;
  dedos.set(evento.pointerId, agora);
  if (dedos.size == 2) {
    const [, parado] = [...dedos].find(([id]) => id != evento.pointerId);
    const separacao = ponto => Math.max(1, Math.hypot(ponto[0] - parado[0], ponto[1] - parado[1]));
    aproxima(separacao(agora) / separacao(antes), (agora[0] + parado[0]) / 2, (agora[1] + parado[1]) / 2);
    return;
  }
  vista.x -= (agora[0] - antes[0]) / vista.zoom;
  vista.z -= (agora[1] - antes[1]) / vista.zoom;
  marcaDesenho();
}

quadro.addEventListener('pointerdown', evento => {
  quadro.setPointerCapture(evento.pointerId);
  dedos.set(evento.pointerId, [evento.offsetX, evento.offsetY]);
});
quadro.addEventListener('pointermove', arrasta);
quadro.addEventListener('pointerup', evento => dedos.delete(evento.pointerId));
quadro.addEventListener('pointercancel', evento => dedos.delete(evento.pointerId));
quadro.addEventListener('pointerleave', () => {
  mouse = null;
  mostraPosicao();
});
quadro.addEventListener('wheel', evento => {
  evento.preventDefault();
  const linhas = evento.deltaMode ? evento.deltaY * 30 : evento.deltaY;
  aproxima(Math.exp(-Math.max(-120, Math.min(120, linhas)) * 0.002), evento.offsetX, evento.offsetY);
}, { passive: false });
quadro.addEventListener('keydown', evento => {
  const vista = vistas[dimensao];
  const passo = { ArrowLeft: [-80, 0], ArrowRight: [80, 0], ArrowUp: [0, -80], ArrowDown: [0, 80] }[evento.key];
  if (passo && vista) {
    evento.preventDefault();
    vista.x += passo[0] / vista.zoom;
    vista.z += passo[1] / vista.zoom;
    marcaDesenho();
  }
  if (evento.key == '+' || evento.key == '=') aproxima(1.4);
  if (evento.key == '-') aproxima(1 / 1.4);
});
new ResizeObserver(marcaDesenho).observe(quadro);

$('mais-perto').addEventListener('click', () => aproxima(1.6));
$('mais-longe').addEventListener('click', () => aproxima(1 / 1.6));
$('ver-tudo').addEventListener('click', () => {
  verTudo();
  marcaDesenho();
});
$('ir-ate').addEventListener('click', evento => {
  const nome = evento.target.closest('button')?.dataset.nome;
  const jogador = aqui().find(j => j.nome == nome);
  if (!jogador) return;
  const [, x, , z] = jogador.onde;
  vistas[dimensao] = { x, z, zoom: Math.max(2, vistas[dimensao]?.zoom || 2) };
  marcaDesenho();
});
aoEscolher($('dimensoes'), botao => {
  dimensao = botao.dataset.dimensao;
  if (!pronto) return;
  mostraNumeros();
  mostraQuemEsta();
  marcaDesenho();
});
buscaMapa();
