# Especificação

## 1. Perfis

| Perfil | Pode | Não pode |
| --- | --- | --- |
| LANCADOR | Lançar despesa e entrada com comprovante; marcar despesa aprovada como paga; propor fornecedor novo (fica pendente) | Aprovar; editar despesa aprovada; editar categorias, alçadas, orçamento |
| FINANCEIRO | Aprovar (1ª aprovação); editar todos os cadastros; importar extrato; conciliar; fechar o mês | Aprovar despesa que ele mesmo lançou |
| SINDICO | Aprovar (2ª aprovação); ver tudo | Editar cadastros e alçadas |
| REVISOR | Ver tudo, incluindo alertas e histórico; comentar despesas; assinar o fechamento do mês | Lançar, aprovar, editar |
| Público (sem login) | Ver o painel de transparência dos meses fechados | Qualquer outra coisa |

Uma pessoa tem um único perfil. Regras fixas para todos:

- Quem lançou uma despesa não pode aprová-la.
- A mesma pessoa não aprova a mesma despesa duas vezes.
- Aprovações nunca são editadas nem apagadas.

## 2. Modelo de dados

Todas as tabelas de negócio têm `criado_em`, `criado_por`, `atualizado_em` e histórico de alterações (Hibernate Envers). Nomes de campos abaixo estão em snake_case, como nas colunas do banco; nas entidades Java viram camelCase.

### Cadastros

**Fornecedor**
- `nome` (único), `documento` (CNPJ ou CPF, só dígitos, opcional), `tipo` (PJ, PF, MORADOR, INTERNO), `categoria_padrao` → Categoria, `chave_pix`, `situacao` (PENDENTE, ATIVO, INATIVO), `grafias_antigas` (texto).
- Validação: CNPJ com 14 dígitos e dígitos verificadores válidos; CPF com 11 e dígitos válidos.
- Fornecedor criado por LANCADOR nasce PENDENTE. Só FINANCEIRO ativa. Despesa com fornecedor PENDENTE não pode ser aprovada.

**Categoria**
- `nome` (único), `grupo` (ORDINARIA, MANUTENCAO, OBRA, TRANSFERENCIA), `permite_fundo_reserva` (bool), `ativa`.

**Contrato**
- `fornecedor`, `objeto`, `categoria`, `valor_mensal_referencia`, `parcelas_totais` (opcional), `inicio`, `fim` (opcional), `indice_reajuste` (texto livre: IPCA, IGP-M, dissídio, outro), `data_base_reajuste`, `pagamento_em_partes` (bool: o mesmo mês é pago em mais de um boleto, como a obra da cobertura), `arquivo_pdf`, `situacao` (VIGENTE, ENCERRADO).
- Derivados: parcelas pagas, próxima parcela, último reajuste observado.

**Orcamento**
- `ano`, `categoria`, `mes` (1–12), `valor_previsto`, `ata` (arquivo ou referência). Único por ano + categoria + mês.

**Alcada**
- Linha única vigente com `limite_uma_aprovacao` (R$ 2.000,00), `limite_assembleia` (R$ 20.000,00), `vigente_desde`, `ata`. Mudança cria nova linha; a antiga fica no histórico.

**Conta**
- `nome`, `banco`, `agencia`, `numero`, `tipo` (CORRENTE, APLICACAO_FUNDO_RESERVA, CARTEIRA_DIGITAL), `saldo_inicial`, `data_saldo_inicial`.
- Contas iniciais: Sicoob conta corrente, aplicação do fundo de reserva (RDC Sicoob) e conta Mercado Pago do condomínio.

**Usuario**
- `email` (único, minúsculas), `nome`, `perfil`, `ativo`. Login só por Google, a partir da fase 7; e-mail precisa estar cadastrado e ativo. Antes disso, o usuário é escolhido num seletor provisório, sem senha. Não é possível desativar o último FINANCEIRO ativo.

### Movimento

**Despesa**
- `codigo` (D0001…, sequencial), `data_lancamento`, `lancado_por`, `fornecedor`, `categoria`, `contrato` (opcional), `descricao`, `competencia` (1º dia do mês), `nf_numero`, `nf_data`, `parcela`, `total_parcelas`, `vencimento`, `data_pagamento`, `forma_pagamento` (PIX, BOLETO, TED, DEBITO_AUTOMATICO, CAIXA_PEQUENO), `conta`, `origem_recurso` (SALDO_EM_CONTA, PREVISAO_ORCAMENTARIA, FUNDO_RESERVA), `valor_liquido`, `iss_retido`, `federal_retido`, `valor_total` (calculado, não editável), `tipo_gasto` (FIXO, EVENTUAL), `status`, `motivo_cancelamento`, `estorno_de` (FK opcional para Despesa), `achados_migracao` (texto, só migrados), `valor_total_planilha_antiga`, `justificativa_valor` (texto).
- Status: LANCADA → APROVADA → PAGA → CONCILIADA; ou RECUSADA; ou CANCELADA; ou MIGRADA (só carga inicial).

**Comprovante**
- `despesa` ou `entrada`, `arquivo`, `tipo` (NF, BOLETO, COMPROVANTE_PAGAMENTO, CONTRATO, ATA, OUTRO), `sha256` (calculado no upload), `url_externa` (para os links do Drive migrados), `url_drive_espelho` (link do arquivo enviado ao Drive pelo espelho).

**Aprovacao**
- `despesa`, `usuario`, `perfil_no_momento`, `decisao` (APROVADA, RECUSADA), `motivo` (obrigatório quando RECUSADA), `data_hora`. Só inserção.

**Entrada**
- `data`, `conta`, `pagante`, `forma_recebimento` (PIX, TED), `origem` (GARANTIDORA_REPASSE, GARANTIDORA_ADIANTAMENTO, RESERVA_AREA_COMUM, PATROCINIO, ENERGIA_MINIMERCADO, JUDICIAL, REEMBOLSO_COMPRA, TRANSFERENCIA_INTERNA, OUTROS), `descricao`, `valor`, `competencia`, `status` (LANCADA, CONCILIADA).
- GARANTIDORA_ADIANTAMENTO é dívida, não receita: aparece separado nos relatórios.

**TransferenciaInterna**
- `data`, `conta_origem`, `conta_destino`, `valor`, `motivo`. Aplicação e resgate do fundo de reserva e envio para a conta Mercado Pago entram aqui, nunca como despesa. Campo `tarifa` para o custo do resgate.

**LancamentoExtrato**
- `conta`, `fitid`, `data`, `valor` (negativo = saída), `memo`, `arquivo_origem`, `importado_em`, `status_conciliacao` (PENDENTE, CONCILIADO, AMBIGUO, SEM_CORRESPONDENTE, IGNORADO), vínculo genérico para Despesa, Entrada ou TransferenciaInterna, `conciliado_por`, `metodo` (AUTOMATICO, MANUAL), `motivo_manual`.
- Único por `conta` + `fitid`.

**Fechamento**
- `mes` (1º dia), `fechado_por`, `fechado_em`, `assinado_por` (REVISOR), `assinado_em`, `saldos` (JSON por conta: calculado x extrato), `observacoes`.

**Alerta**
- `despesa`, `regra` (código da regra), `mensagem`, `criado_em`, `resposta`, `respondido_por`, `respondido_em`. Gerado pelos serviços; nunca editado à mão, só respondido.

## 3. Regras de negócio

Cada regra tem um código. Regras de bloqueio impedem salvar; regras de alerta permitem salvar e criam um Alerta.

### Bloqueio (validação no salvamento)

| Código | Regra |
| --- | --- |
| B01 | `valor_liquido` > 0 |
| B02 | `valor_total` = líquido + ISS + federal (calculado pelo sistema) |
| B03 | Datas entre 2020-01-01 e hoje + 365 dias |
| B04 | Mesma combinação fornecedor + NF + parcela + competência não pode existir em outra despesa não cancelada |
| B05 | `parcela` entre 1 e `total_parcelas` |
| B06 | Se `contrato` informado: `total_parcelas` = `parcelas_totais` do contrato, e a parcela não pode repetir outra já lançada no mesmo contrato |
| B07 | `origem_recurso` = FUNDO_RESERVA só se `categoria.permite_fundo_reserva`, ou se houver comprovante do tipo ATA |
| B08 | Pelo menos um comprovante do tipo NF ou BOLETO para salvar como LANCADA. Exceção: tarifa bancária gerada a partir do extrato já conciliado (o comprovante é o próprio extrato) |
| B09 | Despesa de mês fechado não pode ser criada nem editada. Correção vira estorno no mês aberto |
| B10 | Depois de APROVADA, só `data_pagamento`, `conta` e comprovantes de pagamento podem mudar |
| B11 | Despesa com valor diferente do `valor_mensal_referencia` do contrato em mais de 1% exige `justificativa_valor` |

### Alerta

| Código | Regra |
| --- | --- |
| A01 | NF emitida mais de 7 dias depois do pagamento |
| A02 | NF com mais de 180 dias em pagamento à vista |
| A03 | Valor da despesa recorrente (mesmo fornecedor e categoria) fora da faixa média ± 2 desvios dos últimos 12 meses, mínimo de 6 ocorrências |
| A04 | Reajuste: valor mensal do contrato subiu sem registro de reajuste ou fora da data-base |
| A05 | Competência citada na descrição diferente do campo competência |
| A06 | Mesmo fornecedor e categoria com duas despesas na mesma competência (exceto contratos com `pagamento_em_partes`, como a obra da cobertura) |
| A07 | Despesa paga com fundo de reserva (sempre avisa o síndico e o revisor) |
| A08 | Gasto da categoria no mês acima do orçamento previsto |
| A09 | Despesa APROVADA há mais de 5 dias sem pagamento |
| A10 | Mesmo arquivo (`sha256`) anexado a duas despesas diferentes |

### Aprovação

- Aprovações necessárias: 1 se `valor_liquido` ≤ `limite_uma_aprovacao`; 2 se maior.
- Acima de `limite_assembleia`: além das 2 aprovações, exige comprovante do tipo ATA.
- Aprovador precisa ter perfil FINANCEIRO ou SINDICO, ser diferente de `lancado_por` e não ter aprovado a mesma despesa.
- Com 2 aprovações exigidas, uma deve ser do FINANCEIRO e outra do SINDICO.
- Recusa exige motivo e leva a despesa a RECUSADA. Quem lançou corrige criando outra despesa.
- A mudança de status é feita só pelo serviço `aprovar_despesa`/`recusar_despesa`, em transação, com bloqueio pessimista da despesa (`PESSIMISTIC_WRITE`) para evitar duas aprovações simultâneas.

### Conciliação

- Importação OFX: lê `ACCTID`, `FITID`, `DTPOSTED`, `TRNAMT`, `NAME`, `MEMO`. Arquivos em ISO-8859-1 ou UTF-8. Reimportar o mesmo arquivo não duplica (único por conta + FITID). Referência de lógica em `docs/referencia_importador_ofx.gs`.
- Automática, para saídas: casa com Despesa PAGA ou MIGRADA de mesmo `valor_liquido` (diferença < R$ 0,01), mesma conta e `data_pagamento` a até 3 dias. Uma candidata: CONCILIADO. Mais de uma: AMBIGUO. Nenhuma: tenta TransferenciaInterna; senão SEM_CORRESPONDENTE.
- Automática, para entradas: casa com Entrada de mesmo valor e data a até 3 dias.
- Manual: FINANCEIRO escolhe o vínculo e informa motivo.
- Despesa conciliada passa de PAGA para CONCILIADA.

### Fechamento do mês

Só FINANCEIRO fecha. Pré-condições, todas verificadas pelo sistema:

1. Extrato importado de todas as contas ativas cobrindo o mês inteiro.
2. Nenhum lançamento de extrato do mês PENDENTE ou AMBIGUO.
3. Nenhum Alerta do mês sem resposta.
4. Saldo calculado = saldo do extrato em cada conta (tolerância zero).
5. Espelho na planilha do mês sem eventos pendentes, com erro ou divergentes (FIN-088).

Depois de fechado, o REVISOR assina. Só meses assinados aparecem no painel público. Não existe reabertura: correção é estorno no mês aberto.

## 4. Telas

### Gestão (com login, responsivas)

| Tela | Perfis | Conteúdo |
| --- | --- | --- |
| Início | todos | Pendências por perfil (a aprovar, a pagar, sem correspondente, alertas), total do mês x previsto, gasto por categoria, uso do fundo de reserva no mês e em 12 meses, parcelas vencendo em 30 dias |
| Nova despesa | LANCADOR | Formulário com upload pelo celular (câmera), fornecedor e contrato com busca, preenchimento automático de categoria, parcela e valor de referência |
| A aprovar | FINANCEIRO, SINDICO | Fila por vencimento; cada item mostra alertas, comprovantes e contador "1 de 2"; botões Aprovar e Recusar (motivo) |
| A pagar | LANCADOR | Aprovadas por vencimento; Marcar como paga com data, conta e comprovante |
| Despesas | todos | Busca e filtros (mês, fornecedor, categoria, status, com alerta); ficha com histórico de aprovações e alterações |
| Extrato e conciliação | FINANCEIRO | Upload de OFX; listas Sem correspondente e Ambíguos; vínculo manual |
| Fechamento | FINANCEIRO, REVISOR | Checklist com estado de cada pré-condição; Fechar; Assinar |
| Relatórios | FINANCEIRO, SINDICO, REVISOR | Previsto x realizado; despesas por fornecedor; contratos e reajustes; fundo de reserva; exportação CSV e PDF do mês |
| Cadastros | conforme perfil | Telas Thymeleaf de lista, busca e formulário para cada cadastro, seguindo o DESIGN.md |

### Painel público (sem login)

URL pública, só leitura, só meses assinados:

- Resumo do mês: entradas, saídas, saldo por conta, saldo do fundo de reserva, comparação com o mês anterior.
- Para onde vai o dinheiro: gasto por categoria no mês e no ano; previsto x realizado.
- Evolução: gasto dos últimos 12 meses; uso do fundo de reserva mês a mês.
- Contratos: fornecedor, objeto, valor mensal, último reajuste, parcelas restantes.
- Despesas do mês: fornecedor, categoria, valor, data e comprovante (link assinado). Fornecedores do tipo MORADOR aparecem como "Reembolso a morador".

## 5. Notificações (e-mail)

| Evento | Destinatário |
| --- | --- |
| Despesa lançada | FINANCEIRO |
| 1ª aprovação de despesa que exige 2 | SINDICO |
| Despesa aprovada ou recusada | quem lançou |
| Alerta A07 (fundo de reserva) | SINDICO e REVISOR |
| Lançamento de extrato SEM_CORRESPONDENTE | FINANCEIRO e SINDICO |
| A09 diário | quem lançou |
| Dia 5 do mês: lembrete de fechamento | FINANCEIRO |
| Mês assinado | todos os usuários |

Envio assíncrono simples (comando agendado por cron ou tarefa do provedor de hospedagem). Sem fila complexa na primeira versão.
