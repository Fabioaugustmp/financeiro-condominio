# Achados da planilha atual

Erros reais encontrados nas 553 despesas pagas de 01/11/2025 a 31/10/2026 (`dados/despesas_migradas.csv`, coluna `achados_migracao`). Cada grupo abaixo é a razão de existir de uma regra e deve virar teste com esses IDs como fixture.

| Achado | Quantidade | IDs de exemplo | Regra que impede ou avisa |
| --- | --- | --- | --- |
| Fornecedor escrito de várias formas ("UBER DO BRASIL TERCNOLOGIA", "CONZIGAZ SP", "BR CONS ADM CONS" e "BR CONSORCIOS") | 52 nomes padronizados; grafias em `fornecedores.csv` | todos | Fornecedor só por cadastro; B04 |
| Fundo de reserva pagando despesa ordinária (seguro, ISS, dedetização, cestas de Natal, parcela da obra) | 30 lançamentos, R$ 48.177,28 | D0004, D0005 | B07, A07 |
| Total diferente de líquido + retenções | 11 | D0048, D0096, D0249, D0296, D0483 | B02 |
| Valor total digitado como texto ("9,607,36", "33,109,76") | 2 | D0059, D0349 | B02 |
| Valor total zerado | 1 | D0300 | B01, B02 |
| Data impossível (anos 0252, 0226, 0026, 0202) | 4 | D0163, D0182, D0328, D0504 | B03 |
| NF emitida bem depois do pagamento | 10 | D0158, D0177, D0187, D0220 | A01 |
| NF com mais de 6 meses em pagamento à vista | 2 | D0090, D0365 | A02 |
| Competência no texto incompatível com o pagamento ("02-2025" pago em mar/2026) | 12 | D0151, D0225, D0269 | A05 |
| Mesma competência lançada duas vezes ("JAN/2026" em dois meses) | 2 | D0141, D0188 | A06 |
| Contrato de 36 parcelas lançado como "01/01" no meio da série | 4 | D0037, D0038, D0364, D0365 | B06 |
| Total de parcelas diferente do resto da série (18/46 num contrato de 48) | 3 | D0315 | B06 |
| Transferência para a conta Mercado Pago do condomínio lançada como despesa | 18, R$ 4.399,50 | categoria "Transferência interna" | TransferenciaInterna |
| Sem comprovante | 25 (22 são tarifas do Sicoob) | categoria "Tarifas bancárias" | B08; tarifa conciliada pelo extrato dispensa comprovante |

## Fatos do período que o sistema precisa mostrar

- **Reajustes sem registro de contrato:** mão de obra (Guardia) de R$ 66.675,00 para R$ 73.211,08 em jan/2026 (+9,8%); síndico de R$ 4.554,00 para R$ 4.863,00 (+6,8%); manutenção dos elevadores (Otis) de R$ 2.045,02 para R$ 2.136,26 em dez/2025 (+4,5%); advogado de R$ 1.400,00 para R$ 1.500,00. A regra A04 deve disparar para esses casos quando não houver reajuste registrado no contrato.
- **Adiantamentos da garantidora:** R$ 10.000,00 por mês desde jul/2026 para pagar a obra da cobertura. Entram como Entrada GARANTIDORA_ADIANTAMENTO e aparecem como dívida.
- **Tarifas de resgate do fundo de reserva:** cerca de 2% por resgate na planilha original (aba Fundo de Reserva). TransferenciaInterna precisa do campo `tarifa` para que esse custo apareça no relatório.

## Tratamento na migração

- As 18 linhas da categoria "Transferência interna" viram TransferenciaInterna (conta Sicoob → conta Mercado Pago), não Despesa.
- Despesas com data inválida entram com `data_pagamento` vazia e o valor original em `data_pagamento_original`; ficam com alerta até alguém corrigir.
- Os links do Google Drive em `comprovantes` (separados por vírgula ou ponto e vírgula) viram um Comprovante cada, com `url_externa`.
- A coluna `achados_migracao` é preservada como texto; os Alertas são recalculados pelas regras do sistema e podem diferir dela. A diferença é informação útil, não erro.
