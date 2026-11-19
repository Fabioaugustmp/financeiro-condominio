/**
 * Importação de extrato OFX e conciliação com a aba Despesas.
 * Uso: Extensões > Apps Script, cole este código, salve e recarregue a planilha.
 * Aparece o menu "Financeiro".
 */
const PASTA_OFX = 'Extratos OFX';   // pasta no seu Google Drive onde ficam os arquivos .ofx
const TOLERANCIA_DIAS = 3;          // diferença máxima entre a data do extrato e a data do pagamento

function onOpen() {
  SpreadsheetApp.getUi()
    .createMenu('Financeiro')
    .addItem('Importar extratos OFX', 'importarOFX')
    .addItem('Conciliar extrato com despesas', 'conciliar')
    .addToUi();
}

function importarOFX() {
  const ui = SpreadsheetApp.getUi();
  const sh = SpreadsheetApp.getActive().getSheetByName('Extrato');
  const pastas = DriveApp.getFoldersByName(PASTA_OFX);
  if (!pastas.hasNext()) {
    ui.alert('Crie no Google Drive uma pasta chamada "' + PASTA_OFX + '" e coloque os arquivos .ofx nela.');
    return;
  }
  const pasta = pastas.next();
  const ultima = sh.getLastRow();
  const existentes = new Set(
    ultima > 1 ? sh.getRange(2, 1, ultima - 1, 2).getDisplayValues().map(r => r[1] + '|' + r[0]) : []
  );
  const novas = [];
  const agora = new Date();
  const arquivos = pasta.getFiles();
  while (arquivos.hasNext()) {
    const arq = arquivos.next();
    if (!/\.ofx$/i.test(arq.getName())) continue;
    const txt = arq.getBlob().getDataAsString('ISO-8859-1');
    const conta = ((txt.match(/<ACCTID>([^<\r\n]+)/i) || [])[1] || '').trim();
    txt.split(/<STMTTRN>/i).slice(1).forEach(bloco => {
      const tag = t => {
        const m = bloco.match(new RegExp('<' + t + '>([^<\\r\\n]*)', 'i'));
        return m ? m[1].trim() : '';
      };
      const fitid = tag('FITID');
      const chave = conta + '|' + fitid;
      if (!fitid || existentes.has(chave)) return;   // reimportar o mesmo arquivo não duplica
      existentes.add(chave);
      const d = tag('DTPOSTED');
      const data = new Date(Number(d.substr(0, 4)), Number(d.substr(4, 2)) - 1, Number(d.substr(6, 2)));
      const valor = parseFloat(tag('TRNAMT').replace(',', '.'));
      const memo = [tag('NAME'), tag('MEMO')].filter(String).join(' - ');
      novas.push([fitid, conta, data, memo, valor, valor < 0 ? 'Débito' : 'Crédito', '', 'Pendente', agora]);
    });
  }
  if (novas.length) {
    const inicio = sh.getLastRow() + 1;
    sh.getRange(inicio, 1, novas.length, 2).setNumberFormat('@');
    sh.getRange(inicio, 1, novas.length, 9).setValues(novas);
    sh.getRange(inicio, 3, novas.length, 1).setNumberFormat('dd/mm/yyyy');
    sh.getRange(inicio, 5, novas.length, 1).setNumberFormat('#,##0.00;(#,##0.00)');
  }
  ui.alert(novas.length + ' lançamentos novos importados do extrato.');
}

function conciliar() {
  const ss = SpreadsheetApp.getActive();
  const ex = ss.getSheetByName('Extrato');
  const de = ss.getSheetByName('Despesas');
  if (ex.getLastRow() < 2 || de.getLastRow() < 2) return;

  const E = ex.getRange(2, 1, ex.getLastRow() - 1, 9).getValues();
  const D = de.getRange(2, 1, de.getLastRow() - 1, 20).getValues();
  // colunas em Despesas (base 0): A=0 ID, K=10 data do pagamento, N=13 valor líquido, T=19 status
  const usados = new Set(E.map(r => r[6]).filter(String));
  const DIA = 86400000;
  let ok = 0, ambiguas = 0, sem = 0;

  E.forEach(r => {
    if (r[6] || r[5] !== 'Débito') return;           // já vinculada, ou é crédito
    const valor = Math.abs(Number(r[4]));
    const data = new Date(r[2]).getTime();
    const candidatas = D.filter(d =>
      d[0] && !usados.has(d[0]) && d[10] instanceof Date &&
      Math.abs((Number(d[13]) || 0) - valor) < 0.005 &&
      Math.abs(d[10].getTime() - data) <= TOLERANCIA_DIAS * DIA &&
      d[19] !== 'Recusada');
    if (candidatas.length === 1) {
      r[6] = candidatas[0][0]; r[7] = 'Conciliada'; usados.add(candidatas[0][0]); ok++;
    } else if (candidatas.length > 1) {
      r[7] = 'Ambígua: ' + candidatas.map(c => c[0]).join(', '); ambiguas++;
    } else {
      r[7] = 'Sem lançamento correspondente'; sem++;
    }
  });
  ex.getRange(2, 1, E.length, 9).setValues(E);

  const conciliadas = new Set(E.filter(r => r[7] === 'Conciliada').map(r => r[6]));
  const status = de.getRange(2, 20, D.length, 1).getValues();
  D.forEach((d, i) => {
    if (conciliadas.has(d[0]) && status[i][0] === 'Paga') status[i][0] = 'Conciliada';
  });
  de.getRange(2, 20, D.length, 1).setValues(status);

  SpreadsheetApp.getUi().alert(
    'Conciliadas: ' + ok + '\nAmbíguas (mais de uma despesa possível): ' + ambiguas +
    '\nSaídas do banco sem lançamento: ' + sem);
}
