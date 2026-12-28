import { $, aoEscolher, buscaJson, dia, el, hora } from './base.js';
import { rosto } from './skins.js';

const FILTROS = {
  falas: ['fala'],
  comandos: ['comando', 'info'],
  conquistas: ['conquista'],
  avisos: ['aviso', 'entrou', 'saiu', 'morte'],
};
const DO_SERVIDOR = ['Server', 'Rcon'];
const GUARDA = 1000;
let mensagens = [];
let inicio = 0;
let existe = true;
let filtro = 'tudo';
let jogadores = [];

/** O nome pode vir com o título na frente, como em "[Wanderer V] Fulano". */
function icone(nome) {
  if (!nome || nome == '@' || DO_SERVIDOR.includes(nome)) return el('i');
  const limpo = nome.split(' ').at(-1);
  return rosto(jogadores.find(jogador => jogador.nome == limpo) || { nome: limpo });
}

function linha(mensagem) {
  const nome = DO_SERVIDOR.includes(mensagem.nome) ? 'Server' : mensagem.nome;
  const separa = mensagem.tipo == 'info' || mensagem.tipo == 'fala' ? ': ' : ' ';
  const texto = mensagem.tipo == 'comando' ? el('code', '', mensagem.texto) : mensagem.texto;
  const corpo = el('span', '', nome ? el('b', '', nome + separa) : null, texto);
  return el('li', mensagem.tipo, el('time', '', hora(mensagem.t)), icone(mensagem.nome), corpo);
}

function divisoria(texto) {
  const nova = el('li', 'dia', texto);
  nova.lang = 'pt-BR';
  return nova;
}

function semMensagem() {
  if (mensagens.length) return 'Nada deste tipo ainda.';
  return existe ? 'Ninguém falou nada ainda.' : 'O servidor ainda não gravou nenhuma conversa.';
}

function mostraMensagens() {
  const lista = $('conversa');
  const noFim = lista.scrollHeight - lista.scrollTop - lista.clientHeight < 40;
  const posicao = lista.scrollTop;
  const linhas = [];
  let ultimoDia = '';
  for (const mensagem of mensagens) {
    if (filtro != 'tudo' && !FILTROS[filtro].includes(mensagem.tipo)) continue;
    const esteDia = dia(mensagem.t);
    if (esteDia != ultimoDia) linhas.push(divisoria(esteDia));
    ultimoDia = esteDia;
    linhas.push(linha(mensagem));
  }
  lista.replaceChildren(...linhas.length ? linhas : [divisoria(semMensagem())]);
  lista.scrollTop = noFim ? lista.scrollHeight : posicao;
}

function mostraEventos(eventos) {
  const lista = $('eventos');
  const posicao = lista.scrollTop;
  const linhas = eventos.map(evento => {
    const texto = el('span', '', evento.nome ? el('b', '', evento.nome + ' ') : null, evento.texto);
    return el('li', evento.tipo, el('time', '', hora(evento.t)), el('i'), texto);
  });
  lista.replaceChildren(...linhas.length ? linhas : [el('li', 'dia', 'Nada nas últimas 24 horas.')]);
  lista.scrollTop = posicao;
}

export function mostraChat(dados) {
  jogadores = dados.jogadores;
  mostraEventos(dados.eventos);
}

export function mostraFimDoChat() {
  $('conversa').scrollTop = $('conversa').scrollHeight;
}

async function buscaMensagens() {
  try {
    let resposta = await buscaJson('/api/chat?depois=' + (mensagens.at(-1)?.n || 0));
    const recomecou = resposta.inicio != inicio;
    if (recomecou && mensagens.length) {
      mensagens = [];
      resposta = await buscaJson('/api/chat?depois=0');
    }
    if (recomecou || resposta.linhas.length || resposta.existe != existe) {
      inicio = resposta.inicio;
      existe = resposta.existe;
      mensagens = mensagens.concat(resposta.linhas).slice(-GUARDA);
      mostraMensagens();
    }
  } catch (erro) {
    console.error(erro);
  }
  setTimeout(buscaMensagens, document.hidden ? 15000 : 2000);
}

aoEscolher($('filtro-do-chat'), botao => {
  filtro = botao.dataset.filtro;
  mostraMensagens();
  mostraFimDoChat();
});
document.addEventListener('skin', mostraMensagens);
buscaMensagens();
