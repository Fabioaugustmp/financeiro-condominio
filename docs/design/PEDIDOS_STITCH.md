# Pedidos para o Stitch

Projeto no Stitch: **Condo Financial Management System**. O Claude Code acessa esse projeto pelo MCP (`.mcp.json`) e baixa as telas sozinho; você só precisa gerá-las no Stitch, ou pedir ao Claude Code que gere a partir destes pedidos.

Como usar:

1. No Stitch, crie um projeto e, antes da primeira tela, cole o bloco **Regras gerais**. Se o Stitch oferecer importar um DESIGN.md, importe `docs/design/DESIGN.md`.
2. Se tiver uma referência visual que você gosta (o app do seu banco, um painel que usa no trabalho), use a opção de extrair o design de uma URL antes dos pedidos.
3. Gere uma tela por vez, colando o pedido correspondente. Os pedidos estão em inglês, que o Stitch entende melhor, e pedem os textos da tela em português.
4. Exporte o HTML de cada tela para `docs/design/telas/` com o nome indicado e o DESIGN.md atualizado para `docs/design/`.

Os dados dos pedidos são reais (outubro/2026), exceto onde está marcado como exemplo.

---

## Regras gerais (colar primeiro)

```
Financial control web app for a residential condominium in Brazil. Users are the building manager, the treasurer and an office clerk who approve and check payments. All on-screen text in Brazilian Portuguese.

Style: sober work tool, not a marketing page. Light theme. Background #F7F7F5, surfaces #FFFFFF, 1px borders #E3E2DE, text #1F1F1D, secondary text #5F5E5A. One accent color only, deep green #1F5C4A, for the primary button, links and active menu item. Red #A32D2D only for alerts, amber #854F0B for pending items, green #3B6D11 for approved/reconciled. Font IBM Plex Sans, weights 400 and 600. Money and dates use tabular numbers, right-aligned in tables. Corners 6px on buttons and inputs, 8px on panels. No shadows.

Do not use: gradients, glassmorphism, glow, purple or pink, emojis, decorative icons, illustrations, stock images, oversized rounded cards for lists of values, marketing copy like "Welcome back" or "Boost your finances", invented metrics. Lists of money are tables on desktop and compact two-line lists on mobile. Only one primary button per screen. Status always shown as text plus color.

Money format: R$ 73.211,08. Dates: 16/10/2026. Billing month: 10/2026. Installments: 22 de 36.
```

---

## 1. Início (`telas/inicio.html`)

```
Screen: "Início", dashboard for the treasurer, desktop and mobile versions.

Top bar: condominium name "Residencial Padre Pereira", month selector "Outubro/2026", and a compact user selector "Usando como: Responsável financeiro" (there is no login yet; this selector switches the current user).

Row of 4 numbers (label above, number below, small comparison under it):
- "Pago no mês" R$ 193.074,81 · "R$ 3.201,12 acima de setembro"
- "Pago com fundo de reserva" R$ 8.569,55 · "4,4% do total pago"
- "Aguardando sua aprovação" 4 · link "Ver fila"
- "Saídas do banco sem lançamento" 1 · link "Conferir"

Section "Gasto por categoria" as a horizontal bar list, values right-aligned:
Mão de obra terceirizada R$ 58.093,01; Água e esgoto R$ 34.055,14; Segurança e monitoramento R$ 27.236,05; Obra cobertura garagem R$ 26.383,33; Impostos retidos R$ 17.087,86; Energia solar R$ 7.622,57.

Section "Parcelas vencendo em 30 dias" as a compact table: Fornecedor, Contrato, Parcela, Vencimento, Valor.
Rows: New Line Segurança, Monitoramento, 23 de 36, 16/11/2026, R$ 6.067,75 · New Line Segurança, Implantação, 23 de 36, 16/11/2026, R$ 19.530,00 · BR Consórcios, Cobertura das vagas, 24 de 48, 08/11/2026, R$ 2.785,00 (example value).

Left navigation on desktop, bottom navigation on mobile: Início, Despesas, A aprovar, Extrato, Relatórios, Cadastros.
```

## 2. Nova despesa (`telas/nova-despesa.html`)

```
Screen: "Nova despesa", form for the office clerk, mobile first.

Fields, label above each field:
- Fornecedor (searchable select) filled with "New Line Segurança"
- Contrato (select, shows contracts of the selected supplier) filled with "Monitoramento · R$ 6.500,00/mês · 36 parcelas"
- Categoria (auto-filled, editable) "Segurança e monitoramento"
- Descrição "Serviço de segurança e monitoramento outubro/2026"
- Competência "10/2026"
- Nº da NF "30695", Data da NF "01/10/2026"
- Parcela "23" de "36" (36 is read-only, from the contract)
- Vencimento "16/11/2026"
- Origem do recurso (segmented control): Saldo em conta / Previsão orçamentária / Fundo de reserva; selected "Previsão orçamentária"
- Valor líquido "R$ 6.067,75", ISS retido "R$ 130,00", Tributos federais retidos "R$ 302,25"
- Valor total shown as read-only text: "R$ 6.500,00 · confere com o contrato"
- Comprovantes: button "Tirar foto ou anexar"; list with "NF_30695.pdf · NF · 212 KB" and "boleto_out26.pdf · Boleto · 88 KB"

One primary button at the bottom: "Enviar para aprovação". Secondary text link: "Salvar rascunho".
Show one inline validation example under Nº da NF in red: "Esta NF já foi lançada para este fornecedor nesta parcela." (example state, can be a second variant).
```

## 3. A aprovar (`telas/a-aprovar.html`)

```
Screen: "A aprovar", approval queue for the treasurer and the building manager.

Header with counter "4 despesas aguardando" and filter chips: Todas, Com alerta, Acima de R$ 2.000.

Desktop table columns: Vencimento, Fornecedor / descrição, Categoria, Origem, Aprovações, Valor. Mobile: two-line list.
Rows:
1. 16/10/2026 · Guardia Administração e Serviços / Mão de obra terceirizada 09/2026 · Mão de obra terceirizada · Previsão orçamentária · "1 de 2" amber · R$ 58.093,01
2. 16/10/2026 · New Line Segurança / Monitoramento 09/2026, parcela 22 de 36 · Segurança e monitoramento · Previsão orçamentária · "0 de 2" · R$ 6.067,75
3. 16/09/2026 · Matabem+ / Dedetização das áreas comuns, parcela 4 de 4 · Dedetização e limpeza · Fundo de reserva · "0 de 1" · R$ 629,36. This row has the alert background and a one-line alert under the supplier: "Fundo de reserva em despesa do orçamento do mês"
4. 26/10/2026 · Barbosa Ferragens / Fita crepe para a portaria · Materiais e compras · Saldo em conta · "0 de 1" · R$ 64,95

Each row opens the expense detail. No approve buttons inside the list.
```

## 4. Ficha da despesa (`telas/ficha-despesa.html`)

```
Screen: expense detail "Despesa D0524", where approval happens.

Header: supplier "Guardia Administração e Serviços", status badge "Aguardando 1 de 2" (amber), big number "R$ 58.093,01" labeled "Valor líquido".

Two-column details on desktop, one column on mobile:
Categoria: Mão de obra terceirizada · Competência: 09/2026 · Contrato: Mão de obra, R$ 73.211,08/mês · Nº da NF: 22885 · Data da NF: 02/10/2026 · Vencimento: 16/10/2026 · Origem: Previsão orçamentária · Conta: Sicoob conta corrente · ISS retido: R$ 3.660,55 · Tributos federais retidos: R$ 11.457,52 · Valor total: R$ 73.211,08 · Lançado por: administração, 04/11/2026 19:34

Alert strip (red left border): "Valor 9,8% acima do registrado até 12/2025 e sem reajuste lançado no contrato. Registre o reajuste ou justifique."

Section "Comprovantes": NF_22885.pdf (NF), boleto_22885.pdf (Boleto).
Section "Aprovações" as a timeline list: "Responsável financeiro · Aprovada · 05/11/2026 08:12". Next pending: "Síndico · aguardando".
Section "Histórico" collapsed by default: "3 alterações".

Actions at the bottom: primary "Aprovar", danger outline "Recusar" (opens a reason field).
```

## 5. Extrato e conciliação (`telas/conciliacao.html`)

```
Screen: "Extrato e conciliação" for the treasurer.

Top: account selector "Sicoob conta corrente", button "Importar OFX", last import "04/11/2026 18:40 · 61 lançamentos".
Summary line: "58 conciliados automaticamente · 2 ambíguos · 1 sem lançamento".

Section "Sem lançamento" (red): table Data, Descrição do banco, Valor, Ação.
Row: 21/10/2026 · PIX ENVIADO (example) · -R$ 350,00 · buttons "Vincular" and "Criar despesa".

Section "Ambíguos" (amber): each item shows the bank line and the candidate expenses.
Bank line: 16/10/2026 · PAGAMENTO DE BOLETO EQUATORIAL · -R$ 126,35
Candidates: "D0525 Equatorial Goiás, Bloco A + áreas comuns, R$ 126,35" and "D0526 Equatorial Goiás, Bloco B, R$ 126,35", each with a "Este" button.

Section "Conciliados" collapsed with count.
```

## 6. Painel dos moradores (`telas/painel-publico.html`)

```
Screen: public transparency page for residents, no login, read-only. Sober and institutional, inspired by Brazil's gov.br design system hierarchy, using the colors above.

Header: "Residencial Padre Pereira · Prestação de contas", month selector "Outubro/2026", note "Mês fechado e conferido em 10/11/2026".

Section "Resumo do mês", four numbers: Entradas R$ 190.473,26 (example) · Saídas R$ 193.074,81 · Saldo em conta (example) · Fundo de reserva (example).
Note under it: "Inclui R$ 10.000,00 de adiantamento da garantidora para a obra da cobertura, a ser devolvido."

Section "Para onde vai o dinheiro": category bars with the same values as the Início screen, plus a "Previsto x realizado" table with columns Categoria, Previsto, Realizado, Diferença.

Section "Contratos": table Fornecedor, Objeto, Valor mensal, Último reajuste, Parcelas restantes. Rows: Guardia, Mão de obra, R$ 73.211,08, +9,8% em 01/2026, — · New Line, Monitoramento, R$ 6.500,00, sem reajuste, 14 · Otis, Manutenção dos elevadores, R$ 2.136,26, +4,5% em 12/2025, —.

Section "Despesas do mês": searchable table Data, Fornecedor, Categoria, Valor, Comprovante (link "ver").

Footer: "Dúvidas sobre alguma despesa? Fale com o conselho pelo e-mail do condomínio." No login button, no personal data.
```

## 7. Fechamento do mês (`telas/fechamento.html`)

```
Screen: "Fechamento · Outubro/2026" for the treasurer and the reviewer.

Checklist of five pre-conditions, each as a row with status text and color, a one-line explanation and a link to fix it:
1. "Extrato importado do mês inteiro" · OK (green) · "Sicoob conta corrente e Mercado Pago até 31/10/2026"
2. "Nenhum lançamento do extrato pendente" · Pendente (amber) · "2 ambíguos, 1 sem lançamento" · link "Conferir"
3. "Alertas respondidos" · Pendente (amber) · "3 alertas sem resposta" · link "Ver alertas"
4. "Saldo calculado igual ao extrato" · OK (green) · "Sicoob: R$ 21.689,26 = R$ 21.689,26"
5. "Planilha FinRPP atualizada" · Erro (red) · "1 envio com erro" · link "Ver espelho"

Primary button "Fechar o mês", disabled while any item is not OK, with the reason in text under it.
Below, section "Assinatura do revisor": "Aguardando fechamento".
Section "Meses anteriores": table Mês, Fechado por, Fechado em, Assinado por, Assinado em.
```

## 8. Espelho na planilha (`telas/espelho.html`)

```
Screen: "Espelho na planilha" for the treasurer. Shows how the system copies records to the Google Sheet "FinRPP".

Top: status line "Modo: Cópia de teste · Planilha: FinRPP (cópia) · Última conferência 19/11/2026 08:00 · sem divergências".
Three numbers: "Enviados hoje" 12 · "Na fila" 1 · "Com erro" 1.

Table "Fila": Registro, Aba, Operação, Situação, Linha na planilha, Tentativas, Ação.
Rows:
- D0601 · Despesas · Criar · Erro (red) · — · 5 · button "Reenviar"; under it in small red text: "Cabeçalho da coluna G diferente do esperado"
- E0230 · Entradas · Criar · Na fila (amber) · — · 0 · —
- D0598 · Despesas · Atualizar · Enviado (green) · 899 · 1 · link "Abrir na planilha"

Section "Linhas na planilha sem registro no sistema" with an empty state text: "Nenhuma linha digitada à mão desde a virada."
```

## 9. Cadastro de fornecedor (`telas/fornecedor.html`)

Serve de modelo para todos os cadastros (categorias, contratos, contas, usuários).

```
Screen: "Fornecedores", list and edit form, desktop and mobile. This is the pattern for every registry screen in the app.

List: search field, filter chips "Ativos", "Pendentes", "Inativos", and a table: Nome, CNPJ/CPF, Tipo, Categoria padrão, Situação, Gasto em 12 meses.
Rows: Guardia Administração e Serviços · 12.345.678/0001-90 (example) · PJ · Mão de obra terceirizada · Ativo · R$ 812.004,11 (example)
New Line Segurança · (empty) · PJ · Segurança e monitoramento · Pendente (amber) "CNPJ não informado" · R$ 72.813,00 (example)

Primary button "Novo fornecedor".
Edit form (side panel on desktop, full page on mobile): Nome, CNPJ ou CPF (validated), Tipo (PJ, PF, Morador, Interno), Categoria padrão, Chave Pix, Situação, Grafias antigas (textarea, "Outros nomes usados na planilha"). Section "Histórico de alterações" collapsed. Primary "Salvar", secondary "Cancelar".
```
