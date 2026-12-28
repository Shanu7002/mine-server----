import { numero } from './base.js';

const ROMANOS = ['0', 'I', 'II', 'III', 'IV', 'V'];
const MAXIMO = 5;

export function progresso(tarefa, doJogador) {
  const nivel = doJogador.niveis[tarefa.id] || 0;
  const feito = doJogador.feito[tarefa.id] || 0;
  const conta = valor => numero(tarefa.id == 'IMMORTAL' ? Math.floor(valor * 10) / 10 : Math.floor(valor));
  if (nivel >= MAXIMO) {
    return { nivel, parte: 0, texto: 'V, máximo', dica: conta(feito) + ' no total. Nível máximo.' };
  }
  const meta = tarefa.metas[nivel];
  const parte = Math.min(99, Math.floor(100 * feito / meta));
  const falta = (tarefa.conta || '%s').replace('%s', conta(meta));
  return {
    nivel,
    parte,
    texto: `${ROMANOS[nivel]}, ${parte}%`,
    dica: `Nível ${ROMANOS[nivel]}. ${conta(feito)} de ${falta} para o nível ${ROMANOS[nivel + 1]}.`,
  };
}
