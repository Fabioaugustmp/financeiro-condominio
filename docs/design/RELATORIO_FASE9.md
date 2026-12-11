# Relatório da fase 9: visual conforme o Stitch

Fase 9 do `docs/PLANO.md` (FIN-091 a FIN-099), mais as listas com busca, filtros, ordenação e paginação (FIN-100 a FIN-102). Tudo está no branch `visual/stitch`.

## O que mudou, tela por tela

| Tela | Task | Mudança principal |
|---|---|---|
| Menu | FIN-091 | Agrupado por assunto (Despesas, Banco, Prestação de contas, Cadastros); no celular, barra inferior com os atalhos do perfil e "Mais". |
| Início | FIN-092 | Pendências em faixas no topo, quatro números do mês, gasto por categoria e parcelas dos próximos 30 dias. |
| A aprovar | FIN-093 | Tabela com vencimento, fornecedor, alerta, origem e aprovações; a aprovação é feita na ficha. |
| Ficha da despesa | FIN-094 | Cabeçalho com situação e valor, faixa de alertas sem resposta, detalhes em duas colunas, comprovantes ao lado das aprovações. |
| Nova despesa | FIN-095 | Quatro seções; valores aceitam vírgula ("1.234,56"); o contrato preenche parcelas e valores. |
| Conciliação | FIN-096 | Sem lançamento, Ambíguos e Aguardando em cartões; vincular, criar despesa e mais ações no próprio item. |
| Fechamento e Espelho | FIN-097 | Checklist com a ação de fechar logo abaixo; assinatura do revisor sempre visível; rótulos do espelho em português. |
| Painel dos moradores | FIN-098 | Padrão gov.br: título, selo de mês conferido, resumo, para onde vai o dinheiro, contratos e despesas. |
| Ficha do fornecedor | FIN-099 | Nome com situação, aviso de CNPJ/CPF pendente, campos em duas colunas, outros nomes da planilha e histórico recolhido. |
| Listas | FIN-100 a FIN-102 | Busca, filtros removíveis, ordenação por coluna e paginação no banco, com o estado na URL. |

## Prints de antes e depois

Os prints ficam em `docs/design/prints/antes/` e `docs/design/prints/depois/`, um por tela e largura (`<tela>-1280.jpg` e `<tela>-390.jpg`).

- **Antes:** código do `main` (571d57a, sem a fase 9).
- **Depois:** branch `visual/stitch`.
- Ambos foram tirados sobre o mesmo banco local de desenvolvimento (`financeiro_main`), com o perfil Financeiro; a Nova despesa foi tirada com o perfil Lançador.
- Cada print mostra só a primeira tela visível, não a página inteira.

| Tela | Computador (1280 px) | Celular (390 px) |
|---|---|---|
| Início | [antes](prints/antes/inicio-1280.jpg) · [depois](prints/depois/inicio-1280.jpg) | [antes](prints/antes/inicio-390.jpg) · [depois](prints/depois/inicio-390.jpg) |
| A aprovar | [antes](prints/antes/a-aprovar-1280.jpg) · [depois](prints/depois/a-aprovar-1280.jpg) | [antes](prints/antes/a-aprovar-390.jpg) · [depois](prints/depois/a-aprovar-390.jpg) |
| Ficha da despesa | [antes](prints/antes/ficha-despesa-1280.jpg) · [depois](prints/depois/ficha-despesa-1280.jpg) | [antes](prints/antes/ficha-despesa-390.jpg) · [depois](prints/depois/ficha-despesa-390.jpg) |
| Nova despesa | [antes](prints/antes/nova-despesa-1280.jpg) · [depois](prints/depois/nova-despesa-1280.jpg) | [antes](prints/antes/nova-despesa-390.jpg) · [depois](prints/depois/nova-despesa-390.jpg) |
| Conciliação | [antes](prints/antes/conciliacao-1280.jpg) · [depois](prints/depois/conciliacao-1280.jpg) | [antes](prints/antes/conciliacao-390.jpg) · [depois](prints/depois/conciliacao-390.jpg) |
| Fechamento | [antes](prints/antes/fechamento-1280.jpg) · [depois](prints/depois/fechamento-1280.jpg) | [antes](prints/antes/fechamento-390.jpg) · [depois](prints/depois/fechamento-390.jpg) |
| Espelho | [antes](prints/antes/espelho-1280.jpg) · [depois](prints/depois/espelho-1280.jpg) | [antes](prints/antes/espelho-390.jpg) · [depois](prints/depois/espelho-390.jpg) |
| Ficha do fornecedor | [antes](prints/antes/fornecedor-1280.jpg) · [depois](prints/depois/fornecedor-1280.jpg) | [antes](prints/antes/fornecedor-390.jpg) · [depois](prints/depois/fornecedor-390.jpg) |
| Lista de despesas | [antes](prints/antes/despesas-1280.jpg) · [depois](prints/depois/despesas-1280.jpg) | [antes](prints/antes/despesas-390.jpg) · [depois](prints/depois/despesas-390.jpg) |
| Painel dos moradores | [antes](prints/antes/painel-publico-1280.jpg) · [depois](prints/depois/painel-publico-1280.jpg) | [antes](prints/antes/painel-publico-390.jpg) · [depois](prints/depois/painel-publico-390.jpg) |

O banco local não tem mês assinado, então os prints do painel dos moradores mostram o estado vazio. O painel preenchido foi conferido numa cópia temporária do banco com outubro assinado, já apagada: [computador](prints/depois/painel-publico-com-mes-1280.jpg) e [celular](prints/depois/painel-publico-com-mes-390.jpg). O orçamento não está carregado no banco local, por isso o "Previsto" aparece zerado.

## Estilos fora dos fragmentos

Procura feita em todos os templates por `style=`, `<style>`, cores fixas (`#rrggbb`), paleta padrão do Tailwind fora dos tokens e valores arbitrários (`[...]`):

- **Nenhum `style=` nem cor fixa nas telas.** O único `th:style` é a largura calculada das barras de categoria.
- **`relatorios/pdf-mensal.html` tem CSS próprio**, de propósito: o gerador de PDF não lê o Tailwind. As cores são as mesmas do DESIGN.md.
- **Números de painel:** 11 cópias à mão foram trocadas pelo fragmento `fragmentos/painel :: numeroTom(rotulo, valor, comparacao, tom)`, que também ganhou o tamanho menor no celular. Isso vale para o relatório do fundo de reserva, o previsto x realizado e o painel dos moradores. O fragmento `numero` continua valendo e chama o `numeroTom`.
- **Exceções que ficaram:** os cartões do Início têm duas linhas de comparação ou um link de ação, e por isso não cabem no fragmento.
- **Valores arbitrários que sobraram** vêm do DESIGN.md: 28 px do número de painel, 1200 px de largura máxima e 3 px da borda da faixa de alerta. Há também larguras de colunas de grade (conciliação e parcelas) e a altura máxima de uma lista rolável.

## Pendências e decisões em aberto

- Os perfis devem ver os mesmos filtros e colunas nas listas?
- Alertas devem abrir em "mais recentes primeiro" (hoje) ou "pendentes primeiro"?
- No celular, os filtros das listas ocupam a primeira tela inteira. Recolhê-los num botão "Filtros" ajudaria.
- O Stitch não gerou o desenho da lista padrão. `docs/design/telas/lista-padrao.html` foi escrito à mão a partir dos fragmentos.
- A ficha do fornecedor do Stitch mostra "Gasto em 12 meses". Isso ficou de fora, porque exige uma consulta nova; fica como sugestão.
