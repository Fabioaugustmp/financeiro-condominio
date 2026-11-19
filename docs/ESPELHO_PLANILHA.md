# Espelho na planilha FinRPP

O sistema tem base própria (PostgreSQL) e ela é a única fonte da verdade. A planilha **FinRPP** continua existindo como espelho: todo registro criado ou alterado no sistema, nas abas que a planilha tem, precisa aparecer nela. O caminho é só um: sistema → planilha. O sistema nunca lê a planilha para alterar a própria base. A única exceção é a carga inicial (épico CARGA).

Planilha de destino: `https://docs.google.com/spreadsheets/d/11DmfXPZsXHedO814PdheH7ewAEz7_QiNZkB31BxCLzk` (dono: conta Google do responsável financeiro). O conteúdo de referência, exportado em 19/11/2026, está em `dados/planilha_espelho_FinRPP_modelo.txt`.

## 1. Regras de ouro (não negociáveis)

1. **Nunca apagar, inserir no meio nem reordenar linhas.** O sistema só escreve na próxima linha vazia ao fim dos dados, ou atualiza uma linha que ele mesmo criou.
2. **Nunca escrever fora das colunas de dados.** Despesas: A–P. Entradas: A–I. Fundo de Reserva/Poupança: A–J. As colunas à direita (R em diante em Despesas, K em diante em Entradas, L em diante no Fundo) têm tabelas de resumo com fórmulas e não podem ser tocadas.
3. **Nunca tocar nas abas Dash e Despesas antigo**, nem em formatação, validação, filtros, fórmulas ou proteção de nenhuma aba.
4. **Nunca usar `values.append`.** A detecção automática de "tabela" do Google pode se confundir com as tabelas de resumo ao lado. Calcule a linha (última linha com valor na coluna A + 1, lendo só a coluna A da aba) e grave com `values.update` no intervalo exato, por exemplo `Despesas!A898:P898`.
5. **Conferir o cabeçalho antes de cada lote de escrita.** A linha 1 de cada aba precisa ser idêntica ao contrato da seção 4. Se for diferente, o espelho para inteiro, nenhum evento é enviado e o FINANCEIRO recebe um alerta. Isso protege contra alguém ter mudado colunas na planilha.
6. **Ler de volta e comparar depois de escrever.** Diferença entre o que foi enviado e o que ficou na célula vira status DIVERGENTE e alerta.
7. **Nada se perde.** O evento de espelho é gravado na mesma transação da alteração de negócio (padrão *outbox*). Se a planilha estiver fora do ar, o evento espera e é reenviado.
8. **Nada se duplica.** Cada linha criada pelo sistema recebe um *developer metadata* do Google Sheets na dimensão da linha, com chave `fin_id` e valor como `D0601` ou `E0123`. Esse marcador acompanha a linha mesmo se alguém ordenar ou inserir linhas. Antes de criar, o sistema procura `fin_id`; se já existir, atualiza em vez de criar.

## 2. O que vai para a planilha, e quando

| Evento no sistema | Aba | Operação |
| --- | --- | --- |
| Despesa marcada como PAGA | Despesas | Nova linha |
| Despesa paga corrigida (mês aberto: comprovante anexado depois, NF, descrição) | Despesas | Atualiza a linha dela |
| Estorno de despesa paga | Despesas | Nova linha com valores negativos e item "ESTORNO DE D0601: motivo" |
| Entrada lançada (exceto TRANSFERENCIA_INTERNA) | Entradas | Nova linha |
| Entrada corrigida (mês aberto) | Entradas | Atualiza a linha dela |
| Estorno de entrada | Entradas | Nova linha com valor negativo |
| Transferência interna envolvendo a conta do fundo de reserva (aplicação ou resgate) | Fundo de Reserva/Poupança | Nova linha |
| Despesa LANCADA, APROVADA ou RECUSADA | nenhuma | A planilha hoje só registra o que foi pago |
| Despesa MIGRADA, entradas e transferências migradas | nenhuma | Já vieram da planilha |
| Fornecedor, categoria, contrato, alçada, aprovação, conciliação, fechamento | nenhuma | A planilha não tem onde guardar |

A despesa entra na planilha só ao ser paga porque é isso que a planilha registra hoje: a coluna Data de Pagamento sempre está preenchida. Assim, uma despesa recusada ou cancelada antes do pagamento nunca chega à planilha e não precisa ser removida dela.

## 3. Formato dos valores

- Gravar com `valueInputOption=USER_ENTERED`. A planilha precisa estar com localidade **pt_BR**; o sistema verifica isso (`spreadsheet.properties.locale`) junto com o cabeçalho.
- **Dinheiro:** número JSON com 2 casas, nunca texto (`2627.47`, não `"R$ 2.627,47"`). A formatação de moeda é da coluna.
- **Datas:** texto `dd/MM/yyyy`. **Carimbo de data/hora:** `dd/MM/yyyy HH:mm:ss`, fuso `America/Sao_Paulo`, com o momento do evento no sistema.
- **Textos que o Google transformaria em número ou data** recebem apóstrofo na frente, que não aparece na célula: Parcelas (`'02/06`), Nº da Nota Fiscal (`'6.181`, `'175/21651879-6`, chaves de 44 dígitos).
- **Maiúsculas:** Recebedor, Pagante, Item/Serviço e Motivo em maiúsculas, como a planilha usa hoje.
- **Mês:** nome do mês em português com inicial maiúscula (`Outubro`), da **competência** do registro. A planilha não tem coluna de ano (ver seção 6).
- **Comprovantes:** links do Google Drive separados por `, ` (seção 5).

## 4. Contrato de colunas

### Aba "Despesas" (A–P)

| Col | Cabeçalho exato | Valor |
| --- | --- | --- |
| A | Carimbo de data/hora | Momento em que a despesa foi marcada como paga |
| B | Recebedor | `fornecedor.nome` |
| C | Item/Serviço | `descricao` |
| D | Valor Liquido | `valor_liquido` |
| E | Parcelas | `'PP/TT` com dois dígitos (`'01/01`) |
| F | Data de Pagamento | `data_pagamento` |
| G | Forma de Pagamento | PIX → `Pix`; BOLETO → `Boleto`; DEBITO_AUTOMATICO → `Débito Automático`; TED → `TED`; CAIXA_PEQUENO → **confirmar** |
| H | Origem de Pagamento | SALDO_EM_CONTA → `Saldo Residual Em Conta`; PREVISAO_ORCAMENTARIA → `Previsão Orçamentária (Demonstrativo do Mês)`; FUNDO_RESERVA → `Fundo de Reserva (10%)` |
| I | Nº da Nota Fiscal | `'` + `nf_numero`, vazio se não houver |
| J | Data da Nota Fiscal | `nf_data` |
| K | Valor do Imposto Retido - Municipal | `iss_retido` (0 se não houver) |
| L | Valor do Imposto Retido - Federal | `federal_retido` (0 se não houver) |
| M | Valor Total | `valor_total` = D + K + L (conferido no envio) |
| N | Mês | Nome do mês da `competencia` |
| O | Tipo de Gasto | FIXO → `Fixo`; EVENTUAL → `Eventual` |
| P | Nota Fiscal/Comprovante de Pagamento/Boleto/Ordem de Serviço | Links do Drive dos comprovantes |

### Aba "Entradas" (A–I)

| Col | Cabeçalho exato | Valor |
| --- | --- | --- |
| A | Carimbo de data/hora | Momento do lançamento |
| B | Pagante | `pagante` |
| C | Valor | `valor` |
| D | Data da Entrada | `data` |
| E | Item/Serviço/Evento | `descricao` |
| F | Forma de Recebimento | PIX → `Pix`; TED → `TED` |
| G | Tipo de Entrada | GARANTIDORA_REPASSE e GARANTIDORA_ADIANTAMENTO → `Garantidora de Crédito`; demais → `Entradas Eventuais` |
| H | Comprovante | Links do Drive |
| I | Mês | Nome do mês da `competencia` |

### Aba "Fundo de Reserva/Poupança" (A–J)

| Col | Cabeçalho exato | Valor |
| --- | --- | --- |
| A | Carimbo de data/hora | Momento do lançamento |
| B | Movimentação | Conta corrente → fundo: `Aplicação`; fundo → conta corrente: `Resgate` |
| C | Aplicação/Resgate | `Fundo de Reserva (10%)` (a planilha também prevê `Poupança`, que o sistema ainda não tem) |
| D | Data da Aplicação/Resgate | `data` |
| E | Valor Liquido | `valor` |
| F | Taxas/Tarifas | `tarifa` (0 se não houver) |
| G | Valor Bruto | `valor` + `tarifa` |
| H | Motivo | `motivo` |
| I | Comprovante | Links do Drive |
| J | Mês | Nome do mês da `competencia` |

## 5. Acesso ao Google

- **Credencial de integração**, separada do login de usuários (que ficou para a fase 7). É uma autorização OAuth dada **uma vez** pela conta dona da planilha, com os escopos `spreadsheets` e `drive.file`. O *refresh token* fica fora do repositório, num caminho configurável (`ESPELHO_TOKEN_PATH`), e o cliente OAuth vem de variáveis de ambiente.
- Por que não conta de serviço: ela consegue editar a planilha se for compartilhada, mas não consegue enviar arquivos para o Drive de uma conta Gmail pessoal (não tem cota de armazenamento). Os comprovantes precisam ir para o Drive para o link funcionar na planilha.
- **Comprovantes:** o sistema envia o arquivo para uma pasta própria no Drive ("Comprovantes - Sistema Financeiro", criada por ele) e grava o link na coluna. O arquivo continua guardado também no armazenamento do sistema.
- **Biblioteca:** `google-auth-library-oauth2-http` para o token e o `RestClient` do Spring para chamar as APIs REST do Sheets v4 e do Drive v3. Sem os clientes Java gerados do Google, que são pesados.

## 6. Problemas atuais da planilha (o sistema não corrige)

Encontrados na exportação de 19/11/2026. O sistema não altera nada disso; ficam registrados para o responsável financeiro decidir.

- **As tabelas de resumo somam por nome do mês, sem ano.** "Abril" junta abril de 2025 e abril de 2026; o mesmo vale para a aba Dash. Linhas novas do sistema entram nessas somas do mesmo jeito.
- **Dash, Entradas de Outubro:** `#REF!`.
- **Despesas:** uma data de pagamento com ano `0226`, uma com data futura (12/2026), dois valores gravados como texto (`9,607,36` e `33,109,76`), forma de pagamento escrita de dois jeitos (`Debito Automatico` e `Débito Automático`) e um carimbo de data/hora repetido.
- **Coluna Mês difere do mês da data** em 24 despesas, 4 entradas e 9 movimentações do fundo. É intencional (competência), por isso o sistema usa a competência.

## 7. Convivência com o formulário Google

Hoje as três abas são preenchidas por formulários Google. Se o formulário e o sistema gravarem o mesmo pagamento, ele aparece duas vezes. Por isso:

- **Até a virada:** o espelho fica no modo `SIMULACAO` (registra no log e na tela o que gravaria) ou grava numa **cópia** da planilha, nunca na planilha real.
- **No mês em paralelo (FIN-073):** o espelho grava na cópia; ao fim do mês, a cópia é comparada com a planilha real alimentada pelo formulário. Diferenças viram ajustes antes da virada.
- **Na virada (FIN-090):** os formulários param de aceitar respostas, o espelho passa a apontar para a planilha real, e a data da virada fica registrada.
- **Depois da virada:** a conferência semanal (FIN-088) avisa sobre linhas novas na planilha sem `fin_id`. Elas foram digitadas à mão e precisam ser lançadas no sistema. O sistema avisa, mas não importa sozinho.

## 8. Pontos a confirmar com o responsável financeiro

O Claude Code deve perguntar antes de implementar a task correspondente:

1. Como despesas pagas por CAIXA_PEQUENO devem aparecer na coluna Forma de Pagamento.
2. Se transferências para a conta Mercado Pago (que não são fundo de reserva) devem aparecer em alguma aba.
3. Se a Poupança será cadastrada como conta no sistema.
