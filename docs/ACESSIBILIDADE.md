# Revisão de acessibilidade e celular (FIN-068)

Lista de verificação aplicada às telas principais do sistema (`/`, `/despesas`, `/despesas/nova`, `/a-aprovar`, `/a-pagar`, `/conciliacao`, `/fechamento`, `/relatorios/*` e `/transparencia`), conforme `docs/design/DESIGN.md` e WCAG 2.1 AA.

## 1. Contraste de cores (WCAG AA ≥ 4,5:1 texto normal)

| Combinação (DESIGN.md) | Razão de contraste | Situação |
| --- | --- | --- |
| `texto` (`#1F1F1D`) em `superficie` (`#FFFFFF`) | 16,5 : 1 | Aprovado (AAA) |
| `texto` (`#1F1F1D`) em `fundo` (`#F7F7F5`) | 15,4 : 1 | Aprovado (AAA) |
| `texto-secundario` (`#5F5E5A`) em `superficie` (`#FFFFFF`) | 6,5 : 1 | Aprovado (AA) |
| `texto-secundario` (`#5F5E5A`) em `fundo` (`#F7F7F5`) | 6,0 : 1 | Aprovado (AA) |
| `destaque` (`#1F5C4A`) em `superficie` (`#FFFFFF`) e branco sobre `destaque` | 7,9 : 1 | Aprovado (AAA) |
| `destaque` (`#1F5C4A`) em `destaque-fundo` (`#E6F0EC`) | 6,9 : 1 | Aprovado (AA) |
| `alerta` (`#A32D2D`) em `alerta-fundo` (`#FCEBEB`) | 5,7 : 1 | Aprovado (AA) |
| `atencao` (`#854F0B`) em `atencao-fundo` (`#FAEEDA`) | 5,5 : 1 | Aprovado (AA) |
| `ok` (`#3B6D11`) em `ok-fundo` (`#EAF3DE`) | 5,4 : 1 | Aprovado (AA) |

- [x] Nenhum status depende apenas de cor: todos os badges e estados combinam texto e cor.

## 2. Navegação por teclado e marcos (landmarks)

- [x] `<html lang="pt-BR">` em todas as páginas (gestão e painel público).
- [x] Link "Pular para o conteúdo" (`#conteudo`) visível ao focar pelo teclado no layout interno e no painel público.
- [x] Regra global `:focus-visible` com borda `2px solid #1F5C4A` (`outline-offset: 2px`) em links, botões, campos, selects, textareas e `<summary>` (`src/main/tailwind/app.css`).
- [x] Marcos `<header>`, `<nav>` com `aria-label` distintos (`Principal` no computador, `Navegação rápida` no celular, `Relatórios` nas abas), `<main id="conteudo">` e `<footer>` no painel público.
- [x] `aria-current="page"` aplicado nos menus desktop, celular e abas de relatórios.
- [x] Hierarquia de cabeçalhos com um único `<h1>` por página seguido de `<h2>` (corrigido `layout.html` para envolver `layout:fragment="titulo-pagina"` dentro de `<h1>`, evitando remoção da tag pelo Layout Dialect).

## 3. Rótulos de formulário e tabelas

- [x] Todos os campos de formulário (`input`, `select`, `textarea`) têm `<label for="...">` associado ou texto envolvente.
- [x] Todas as tabelas de dados usam `<thead>`, `<th scope="col">` e alinhamento tabular à direita (`tabular-nums`) para valores e datas.
- [x] Validações de campo exibem mensagem clara abaixo do campo ou em faixa de alerta.

## 4. Alvos de toque (44 px) e largura de celular (390 px)

- [x] Botões, campos, selects, links de navegação, abas e chips de filtro com altura mínima de 44 px (`min-h-11`).
- [x] Links de comprovantes na fila de aprovação ajustados de `min-h-9` para `min-h-11`.
- [x] `overflow-x: clip` no `body` e `overflow-x-auto` em tabelas largas para evitar rolagem horizontal da página em 390 px.
- [x] Listas financeiras exibem tabela no computador (`hidden md:block`) e lista compacta de duas linhas no celular (`md:hidden`) nas telas Início, Despesas, Relatórios e Painel público.
- [x] Painéis de números respeitam no máximo 4 por linha no computador e 1–2 colunas em telas estreitas.

## 5. Verificação automatizada

- [x] `Fase6WebTest` verifica automaticamente presença de `lang="pt-BR"`, link "Pular para o conteúdo", `<main id="conteudo">`, cabeçalho `<h1>`, `scope="col"` e ausência de problemas estruturais nas telas principais (`/`, `/despesas`, `/relatorios/previsto-realizado`, `/relatorios/fundo-reserva`, `/relatorios/fornecedores-contratos`, `/transparencia`).
