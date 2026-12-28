import { tela } from './base.js';

const CAMISAS = ['#d8453a', '#2f7fd1', '#8a4fd0', '#e08a1e', '#1f9b84', '#c2437f'];
const PELES = ['#e0ac7e', '#c68a5c', '#f0c79c', '#9a6644'];
const CABELOS = ['#3a2516', '#6b4423', '#1c1c20', '#a8702c'];
const prontas = {};
const inventados = {};

function sorteio(nome) {
  let soma = 0;
  for (const letra of nome) soma = soma * 31 + letra.charCodeAt(0) >>> 0;
  return Math.imul(soma ^ soma >>> 15, 2654435761) >>> 0;
}

function inventa(nome) {
  const sorte = sorteio(nome);
  const boneco = tela(16, 32);
  const pincel = boneco.getContext('2d');
  const pele = PELES[sorte >> 3 & 3];
  const cabelo = CABELOS[sorte >> 5 & 3];
  const camisa = CAMISAS[sorte % 6];
  const franja = sorte >> 7 & 1 ? 3 : 1;
  const partes = [
    [4, 0, 8, 8, pele], [4, 0, 8, 2, cabelo], [4, 2, 1, franja, cabelo], [11, 2, 1, franja, cabelo],
    [5, 4, 1, 1, '#fff'], [6, 4, 1, 1, '#22304a'], [9, 4, 1, 1, '#22304a'], [10, 4, 1, 1, '#fff'],
    [7, 6, 2, 1, '#8d4a38'], [0, 8, 16, 12, pele], [0, 8, 16, 5, camisa], [4, 8, 8, 12, camisa],
    [4, 20, 4, 12, '#2b3f6b'], [8, 20, 4, 12, '#22335a'],
  ];
  for (const [x, y, largura, altura, cor] of partes) {
    pincel.fillStyle = cor;
    pincel.fillRect(x, y, largura, altura);
  }
  return boneco;
}

/** Monta o boneco de frente a partir da textura. As antigas, de 64x32, repetem o braço e a perna espelhados. */
function monta(textura, bracoFino) {
  const boneco = tela(16, 32);
  const pincel = boneco.getContext('2d', { willReadFrequently: true });
  const braco = bracoFino ? 3 : 4;
  const nova = textura.naturalHeight >= 64;
  const copia = (x, y, largura, altura, paraX, paraY) =>
    pincel.drawImage(textura, x, y, largura, altura, paraX, paraY, largura, altura);
  const espelha = (x, y, largura, altura, paraX, paraY) => {
    pincel.save();
    pincel.translate(paraX + largura, paraY);
    pincel.scale(-1, 1);
    copia(x, y, largura, altura, 0, 0);
    pincel.restore();
  };

  copia(40, 8, 8, 8, 4, 0);
  const pontos = pincel.getImageData(4, 0, 8, 8).data;
  const temChapeu = nova || pontos.some((valor, i) => i % 4 == 3 && valor < 128);
  pincel.clearRect(0, 0, 16, 32);

  copia(8, 8, 8, 8, 4, 0);
  copia(20, 20, 8, 12, 4, 8);
  copia(44, 20, braco, 12, 4 - braco, 8);
  copia(4, 20, 4, 12, 4, 20);
  if (nova) {
    copia(36, 52, braco, 12, 12, 8);
    copia(20, 52, 4, 12, 8, 20);
    copia(20, 36, 8, 12, 4, 8);
    copia(44, 36, braco, 12, 4 - braco, 8);
    copia(52, 52, braco, 12, 12, 8);
    copia(4, 36, 4, 12, 4, 20);
    copia(4, 52, 4, 12, 8, 20);
  } else {
    espelha(44, 20, braco, 12, 12, 8);
    espelha(4, 20, 4, 12, 8, 20);
  }
  if (temChapeu) copia(40, 8, 8, 8, 4, 0);
  return boneco;
}

function carrega(chave, skin) {
  prontas[chave] = null;
  const textura = new Image();
  textura.crossOrigin = 'anonymous';
  textura.onload = () => {
    prontas[chave] = monta(textura, skin.fina);
    document.dispatchEvent(new Event('skin'));
  };
  textura.onerror = () => setTimeout(() => delete prontas[chave], 60000);
  textura.src = 'https://textures.minecraft.net/texture/' + skin.id;
}

export function corpo(jogador) {
  const skin = jogador.skin;
  const chave = skin && skin.id + skin.fina;
  if (skin && !(chave in prontas)) carrega(chave, skin);
  return skin && prontas[chave] || (inventados[jogador.nome] ??= inventa(jogador.nome));
}

export function rosto(jogador) {
  const cabeca = tela(8, 8);
  cabeca.getContext('2d').drawImage(corpo(jogador), -4, 0);
  return cabeca;
}

export function retrato(jogador) {
  const inteiro = tela(16, 32);
  inteiro.getContext('2d').drawImage(corpo(jogador), 0, 0);
  return inteiro;
}
