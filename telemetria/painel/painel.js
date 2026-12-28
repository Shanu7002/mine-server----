import { $, buscaJson, decimal, duracao, existe, hora, milissegundos, svg, tamanho, tela } from './base.js';
import { mostraChat, mostraFimDoChat } from './chat.js';
import { buscaFicha, mostraJogadores } from './jogadores.js';
import { mostraMapa } from './mapa.js';
import { mostraRanking } from './ranking.js';
import { mostraServidor } from './servidor.js';
import { corpo } from './skins.js';
import { mostraTeste } from './teste.js';

const ABAS = [...document.querySelectorAll('nav a')];
// Onde cada boneco fica na paisagem: o chão em x e y, e a altura do nome.
const LUGARES = [[810, 380, 302], [970, 400, 298], [542, 400, 322], [1098, 420, 318]];
let dados = null;
let ultimoContato = 0;

function mostraNaPaisagem(jogadores) {
  $('gente').replaceChildren(...jogadores.slice(0, LUGARES.length).map((jogador, i) => {
    const [x, chao, alturaDoNome] = LUGARES[i];
    const boneco = svg('image', { x: x - 17, y: chao - 68, width: 34, height: 68, href: corpo(jogador).toDataURL() });
    const nome = svg('text', { x, y: alturaDoNome, 'text-anchor': 'middle' });
    nome.textContent = jogador.nome;
    const grupo = svg('g', {});
    grupo.append(boneco, nome);
    return grupo;
  }));
}

function aviso({ agora, jogo, pc, backup }) {
  if (jogo.ligado && jogo.tick >= 50) {
    return `O servidor está travando: cada tick leva ${milissegundos(jogo.tick)}, e o limite é 50.`;
  }
  if (pc.tomada === false) return 'O notebook do servidor está na bateria.';
  if (pc.disco_livre < 5 * 2 ** 30) return `O disco do notebook está quase cheio: ${tamanho(pc.disco_livre)} livres.`;
  if (backup && !backup.ok) return 'O último backup falhou.';
  if (backup && !backup.la) return 'O arquivo do último backup sumiu da pasta ou mudou de tamanho.';
  if (backup && agora - backup.t > 26 * 3600) return 'Faz mais de um dia sem backup novo.';
  return '';
}

function quemJoga(jogo, jogando) {
  if (!jogo.jogando) return 'Ninguém jogando agora.';
  if (!jogando.length) return jogo.jogando + ' jogando.';
  const nomes = jogando.map(jogador => jogador.nome).join(', ');
  return nomes + (jogando.length == 1 ? ' está jogando.' : ' estão jogando.');
}

function mostraTopo({ agora, jogo }, jogando) {
  const agoraSaoHoras = new Date().getHours();
  const noite = agoraSaoHoras < 6 || agoraSaoHoras >= 18;
  document.documentElement.classList.toggle('noite', noite || !jogo.ligado);
  document.documentElement.classList.toggle('fora', !jogo.ligado);
  $('titulo').textContent = jogo.ligado ? 'Servidor no ar' : 'Servidor fora do ar';
  if (!jogo.ligado) {
    $('quem').textContent = 'O notebook está ligado, mas o Minecraft não responde. Pode estar abrindo.';
    $('estado').textContent = '';
    return;
  }
  const estado = [
    existe(jogo.tps) ? decimal(jogo.tps) + ' TPS' : null,
    jogo.desde ? duracao(agora - jogo.desde) + ' sem reiniciar' : null,
  ];
  $('quem').textContent = quemJoga(jogo, jogando);
  $('estado').textContent = estado.filter(Boolean).join(', ');
}

function mostra() {
  const jogando = dados.jogadores.filter(jogador => jogador.online);
  const texto = aviso(dados);
  $('aviso').hidden = !texto;
  $('aviso').textContent = texto;
  mostraTopo(dados, jogando);
  mostraNaPaisagem(jogando);
  mostraJogadores(dados);
  mostraRanking(dados);
  mostraChat(dados);
  mostraMapa(dados);
  mostraServidor(dados);
  mostraTeste(dados);
}

function semContato() {
  document.documentElement.classList.add('noite', 'fora');
  $('titulo').textContent = 'Notebook sem contato';
  $('quem').textContent = 'Ele pode estar desligado, ou o Tailscale daqui ou de lá caiu.';
  $('estado').textContent = dados ? `Os números abaixo são das ${hora(dados.agora)}.` : '';
  mostraNaPaisagem([]);
}

async function atualiza() {
  try {
    const novos = await buscaJson('/api');
    if (novos.jogo) {
      novos.jogadores.sort((a, b) => b.online - a.online || (b.visto || 0) - (a.visto || 0));
      if (novos.jogo.tps > 20) novos.jogo.tps = 20;
      dados = novos;
      ultimoContato = Date.now();
      mostra();
    }
  } catch (erro) {
    console.error(erro);
    if (Date.now() - ultimoContato > 15000) semContato();
  }
  setTimeout(atualiza, document.hidden ? 20000 : 5000);
}

function abreAba() {
  const escolhida = ABAS.find(aba => aba.hash == location.hash) || ABAS[0];
  for (const aba of ABAS) {
    $(aba.hash.slice(1)).hidden = aba != escolhida;
    if (aba == escolhida) aba.setAttribute('aria-current', 'page');
    else aba.removeAttribute('aria-current');
  }
  if (escolhida.hash == '#chat') mostraFimDoChat();
  if (escolhida.hash == '#jogadores') buscaFicha();
}

function fundoDeTerra() {
  const tons = ['#3b2a1e', '#33241a', '#2c1f16', '#423024'];
  const bloco = tela(16, 16);
  const pincel = bloco.getContext('2d');
  for (let ponto = 0; ponto < 256; ponto++) {
    pincel.fillStyle = tons[Math.floor(Math.random() * tons.length)];
    pincel.fillRect(ponto % 16, Math.floor(ponto / 16), 1, 1);
  }
  document.body.style.backgroundImage = `url(${bloco.toDataURL()})`;
}

addEventListener('hashchange', abreAba);
document.addEventListener('skin', () => dados && mostra());
fundoDeTerra();
abreAba();
atualiza();
