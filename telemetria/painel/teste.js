import {
  $, buscaJson, decimal, diaEHora, distancia, duracao, el, existe, fato, horaComSegundos, milissegundos, numero, ou,
  porcento, redondo, tabela,
} from './base.js';
import { criaGrafico } from './graficos.js';

const pingInteiro = valor => Math.round(valor) + ' ms';
const gigas = valor => decimal(valor) + ' GB';

// Colunas do teste: hora, TPS, tick, pior tick, chunks, entidades, processador, memória, jogando e ping.
const GRAFICOS = [
  { coluna: 1, nome: 'TPS', formato: decimal, minimo: 20 },
  { coluna: 3, nome: 'Pior tick', formato: milissegundos, minimo: 50 },
  { coluna: 9, nome: 'Ping', formato: pingInteiro, minimo: 50 },
  { coluna: 4, nome: 'Chunks abertos', formato: redondo, minimo: 100 },
  { coluna: 6, nome: 'Processador', formato: porcento, minimo: 100 },
  { coluna: 7, nome: 'Memória do jogo', formato: gigas, minimo: 4 },
].map(grafico => criaGrafico($('graficos-do-teste'), grafico, { relogio: horaComSegundos, semDado: 'Sem dado' }));

const FEITOS = [
  ['tempo', duracao],
  ['andou', distancia],
  ['quebrou', numero],
  ['diamantes', numero],
  ['pegou', numero],
  ['mobs', numero],
  ['mortes', numero],
];
const pontosGuardados = {};
let dados = null;
let aberto = null;

// Cada soma do teste é [quantas medidas, total, menor, maior].
const media = medidas => medidas ? medidas[1] / medidas[0] : null;
const menor = medidas => medidas?.[2];
const maior = medidas => medidas?.[3];

function pingGeral(teste) {
  const pings = Object.values(teste.ping);
  if (!pings.length) return null;
  const vezes = pings.reduce((soma, ping) => soma + ping[0], 0);
  const total = pings.reduce((soma, ping) => soma + ping[1], 0);
  return [vezes, total, Math.min(...pings.map(menor)), Math.max(...pings.map(maior))];
}

function relogio(segundos) {
  const total = Math.max(0, Math.round(segundos));
  if (total >= 3600) return duracao(total);
  const minutos = Math.floor(total / 60);
  const resto = total % 60;
  return [minutos ? minutos + ' min' : '', resto || !minutos ? resto + ' s' : ''].filter(Boolean).join(' ');
}

function mostraControles(atual) {
  $('novo-teste').hidden = !!atual;
  $('teste-rodando').hidden = !atual;
  if (atual) {
    const fim = atual.ate ? 'para sozinho em ' + relogio(atual.ate - dados.agora) : 'sem hora para acabar';
    $('nome-do-teste').textContent = atual.nome;
    $('andamento-do-teste').textContent =
      `Rodando há ${relogio(dados.agora - atual.ini)}, ${fim}. Medindo ${atual.alvo || 'todo mundo'}.`;
  }
  const seletor = $('novo-teste').elements.alvo;
  const nomes = dados.jogadores.map(jogador => jogador.nome);
  const mostrados = [...seletor.options].slice(1).map(opcao => opcao.value);
  if (nomes.join() == mostrados.join()) return;
  const escolhido = seletor.value;
  seletor.replaceChildren(new Option('Todo mundo', ''), ...nomes.map(nome => new Option(nome, nome)));
  seletor.value = nomes.includes(escolhido) ? escolhido : '';
}

async function buscaPontos(teste) {
  if (teste.id in pontosGuardados) return;
  pontosGuardados[teste.id] = [];
  try {
    pontosGuardados[teste.id] = (await buscaJson('/api/teste/' + teste.id)).pontos;
    mostraTeste(dados);
  } catch (erro) {
    delete pontosGuardados[teste.id];
    console.error(erro);
  }
}

function mostraGraficos(teste, fim) {
  if (!teste.pontos) buscaPontos(teste);
  const pontos = teste.pontos || pontosGuardados[teste.id];
  const ate = Math.max(fim, teste.ini + 5);
  const furo = Math.max(30, 3 * (ate - teste.ini) / Math.max(1, pontos.length));
  const rotuloDoFim = teste.fim ? horaComSegundos(fim) : 'agora';
  for (const atualiza of GRAFICOS) atualiza({ pontos, inicio: teste.ini, fim: ate, furo, rotuloDoFim });
}

function mostraResultado(teste) {
  const fim = teste.fim || dados.agora;
  const ping = pingGeral(teste);
  const { tps, tick, pior, chunks, entidades, cpu, mem } = teste.soma;
  const fora = teste.fora ? ` O servidor ficou ${relogio(teste.fora)} fora do ar.` : '';
  $('titulo-do-resultado').textContent = teste.nome + (teste.fim ? '' : ', até agora');
  $('quando-foi-o-teste').textContent =
    `${diaEHora(teste.ini)}, ${relogio(fim - teste.ini)}, medindo ${teste.alvo || 'todo mundo'}.${fora}`;
  $('numeros-do-teste').replaceChildren(
    fato('TPS médio', ou(media(tps), decimal), 'No pior momento, ' + ou(menor(tps), decimal)),
    fato('Pior tick', ou(maior(pior), milissegundos), 'Média de ' + ou(media(tick), milissegundos)),
    fato('Ping médio', ou(media(ping), pingInteiro), 'O pior foi ' + ou(maior(ping), pingInteiro)),
    fato('Chunks no pico', ou(maior(chunks), numero), `Com até ${ou(maior(entidades), numero)} entidades`),
    fato('Processador no pico', ou(maior(cpu), porcento)),
    fato('Memória no pico', ou(maior(mem), gigas)),
  );
  mostraGraficos(teste, fim);

  const nomes = dados.jogadores.map(jogador => jogador.nome);
  const linhas = nomes.filter(nome => teste.jog[nome] || teste.ping[nome]).map(nome => {
    const feitos = FEITOS.map(([chave, formato]) => ou(teste.jog[nome]?.[chave], formato));
    return [nome, ou(media(teste.ping[nome]), pingInteiro), ou(maior(teste.ping[nome]), pingInteiro), ...feitos];
  });
  const doTeste = ['Tempo', 'Distância', 'Blocos', 'Diamantes', 'Itens', 'Mobs', 'Mortes'];
  const cabecalho = ['', 'Ping médio', 'Pior ping', ...doTeste];
  $('jogadores-do-teste').replaceChildren(...linhas.length ? [tabela(cabecalho, linhas)] : []);
}

function mostraGuardados(feitos, visto) {
  const linhas = feitos.map(teste => {
    const botao = el('button', 'ligacao', teste.nome);
    botao.type = 'button';
    botao.dataset.id = teste.id;
    if (teste == visto) botao.setAttribute('aria-current', 'true');
    return [
      botao,
      diaEHora(teste.ini),
      relogio(teste.fim - teste.ini),
      teste.alvo || 'Todo mundo',
      ou(media(teste.soma.tps), decimal),
      ou(menor(teste.soma.tps), decimal),
      ou(maior(teste.soma.pior), milissegundos),
      ou(media(pingGeral(teste)), pingInteiro),
    ];
  });
  const cabecalho = ['Teste', 'Quando', 'Durou', 'Quem', 'TPS médio', 'TPS mínimo', 'Pior tick', 'Ping médio'];
  $('testes-guardados').hidden = !feitos.length;
  $('lista-de-testes').replaceChildren(tabela(cabecalho, linhas));
}

export function mostraTeste(novos) {
  dados = novos;
  const { atual, feitos } = dados.teste;
  const visto = feitos.find(teste => teste.id == aberto) || atual || feitos[0];
  mostraControles(atual);
  mostraGuardados(feitos, visto);
  $('resultado-do-teste').hidden = !visto;
  if (visto) mostraResultado(visto);
}

async function pede(pedido, botao) {
  const erro = $('erro-do-teste');
  botao.disabled = true;
  erro.textContent = '';
  try {
    const resposta = await fetch('/api/teste', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(pedido),
      signal: AbortSignal.timeout(8000),
    });
    if (!resposta.ok) throw Error(resposta.status);
    const resultado = await resposta.json();
    erro.textContent = resultado.erro || '';
    if (!resultado.erro) $('novo-teste').reset();
    aberto = null;
    mostraTeste({ ...dados, teste: resultado.teste });
  } catch (falha) {
    console.error(falha);
    erro.textContent = 'O painel não respondeu. Tente de novo.';
  }
  botao.disabled = false;
}

$('novo-teste').addEventListener('submit', evento => {
  evento.preventDefault();
  const { nome, alvo, minutos, comecar } = evento.target.elements;
  const pedido = {
    acao: 'comecar',
    nome: nome.value,
    alvo: alvo.value || null,
    minutos: Number(minutos.value) || null,
  };
  pede(pedido, comecar);
});
$('parar-teste').addEventListener('click', evento => pede({ acao: 'parar' }, evento.currentTarget));
$('lista-de-testes').addEventListener('click', evento => {
  const botao = evento.target.closest('button');
  if (!botao) return;
  aberto = Number(botao.dataset.id);
  mostraTeste(dados);
  $('resultado-do-teste').scrollIntoView({ block: 'nearest' });
});
