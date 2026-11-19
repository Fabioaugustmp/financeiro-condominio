# DESIGN.md: Financeiro do Condomínio

Regras visuais do sistema. Valem para todas as telas, inclusive as que não foram desenhadas no Stitch. Em caso de conflito entre um HTML gerado e este arquivo, este arquivo vence.

## Princípios

1. **Sistema de trabalho, não vitrine.** Quem usa aprova e confere dinheiro. A tela precisa ser lida rápido e sem ambiguidade.
2. **O número é o protagonista.** Valores, datas e status aparecem antes de qualquer decoração.
3. **Uma cor carrega significado.** Cor de destaque só em ação principal e link. Vermelho só em alerta. O resto é cinza.
4. **Densidade de planilha bem feita.** Tabelas com linhas compactas no computador e listas legíveis no celular. Nada de cards gigantes para mostrar um número.
5. **Texto de gente.** Frases curtas, diretas, no tom de um colega do condomínio.

## Proibido

- Gradientes, vidro fosco (glassmorphism), brilho, neon, sombras grandes ou coloridas.
- Roxo, rosa ou azul elétrico como cor principal.
- Emojis e ícones decorativos. Ícone só quando ajuda a reconhecer uma ação (anexar, aprovar, alerta).
- Ilustrações, mascotes, imagens de banco de imagens, telas vazias com desenho.
- Cards arredondados empilhados para mostrar listas de valores. Lista de dinheiro é tabela.
- Textos como "Bem-vindo de volta!", "Vamos lá!", "Turbine suas finanças", "Insights", "Mágica".
- Números de enfeite ou indicadores que ninguém pediu.
- Animações além de transições curtas de estado (até 150 ms).
- Mais de um botão de destaque por tela.

## Cores

Substitua a cor de destaque pela cor do condomínio (fachada ou logo) quando houver. Mantenha o contraste mínimo AA.

| Token | Hex | Uso |
| --- | --- | --- |
| `fundo` | `#F7F7F5` | Fundo da página |
| `superficie` | `#FFFFFF` | Áreas de conteúdo, tabelas, formulários |
| `borda` | `#E3E2DE` | Divisórias e bordas de 1 px |
| `texto` | `#1F1F1D` | Texto principal |
| `texto-secundario` | `#5F5E5A` | Rótulos, datas, informações de apoio |
| `destaque` | `#1F5C4A` | Botão principal, links, item de menu ativo |
| `destaque-fundo` | `#E6F0EC` | Fundo de item selecionado |
| `alerta` | `#A32D2D` | Texto e borda de alerta |
| `alerta-fundo` | `#FCEBEB` | Fundo de linha ou faixa com alerta |
| `atencao` | `#854F0B` | Pendências (aguardando aprovação, vencendo) |
| `atencao-fundo` | `#FAEEDA` | Fundo de pendência |
| `ok` | `#3B6D11` | Conciliada, aprovada |
| `ok-fundo` | `#EAF3DE` | Fundo de status positivo |

Status sempre com **texto e cor**, nunca só cor: "Aguardando 1 de 2", "Aprovada", "Paga", "Conciliada", "Recusada".

## Tipografia

- Fonte: **IBM Plex Sans** (Google Fonts), pesos 400 e 600. Sem outra fonte.
- Números de dinheiro, datas e quantidades com `font-variant-numeric: tabular-nums`, alinhados à direita em tabelas.
- Tamanhos: 14 px corpo no computador, 16 px no celular; 12 px para rótulos; 20 px títulos de página; 28 px só para o número principal de um painel.
- Sem caixa alta em títulos. Só a primeira letra maiúscula.

## Formatos

- Dinheiro: `R$ 73.211,08`. Negativo: `-R$ 1.250,00` em cor `alerta`. Nunca abreviar ("73 mil").
- Data: `16/10/2026`. Competência: `10/2026`. Data e hora: `16/10/2026 14:32`.
- Parcela: `22 de 36`.
- CNPJ: `97.458.533/0001-53`. CPF mascarado em telas de lista: `***.456.789-**`.

## Espaçamento e forma

- Escala de 4 px: 4, 8, 12, 16, 24, 32.
- Bordas de 1 px na cor `borda`. Cantos de 6 px em botões e campos; 8 px em painéis. Sem cantos maiores.
- Sombra: nenhuma, exceto menus suspensos (sombra pequena e neutra).
- Largura máxima do conteúdo no computador: 1200 px.
- Alvos de toque com no mínimo 44 px de altura no celular.

## Componentes

**Tabela.** Cabeçalho em `texto-secundario` 12 px, linhas de 40 px no computador, valores à direita, linha com alerta com fundo `alerta-fundo` e um texto curto do alerta abaixo do fornecedor. No celular, a tabela vira lista: fornecedor e valor na primeira linha, categoria, data e status na segunda.

**Botões.** Principal: fundo `destaque`, texto branco. Secundário: borda `borda`, fundo transparente. Perigoso (Recusar): borda e texto `alerta`. Texto do botão é um verbo: "Aprovar", "Recusar", "Marcar como paga", "Importar extrato".

**Faixa de alerta.** Borda esquerda de 3 px em `alerta`, fundo `alerta-fundo`, texto que diz o problema e o que fazer: "Pago com fundo de reserva, mas dedetização é despesa do orçamento do mês. Anexe a ata ou troque a origem."

**Formulário.** Rótulo acima do campo. Campos obrigatórios sem asterisco solto: o erro aparece embaixo do campo ao salvar. Valores calculados (valor total) aparecem como texto, não como campo editável.

**Comprovantes.** Lista de arquivos com nome, tipo (NF, Boleto, Comprovante) e tamanho. Foto da câmera no celular com um toque.

**Números de painel.** Rótulo em 12 px acima, número em 28 px, comparação em 12 px abaixo ("R$ 4.120,00 acima do previsto"). No máximo quatro por linha no computador, dois no celular.

## Texto

- Português do Brasil, sem jargão de startup.
- Rótulos curtos: "Fornecedor", "Valor líquido", "Origem do recurso".
- Mensagens dizem o que aconteceu e o que fazer: "Esta NF já foi lançada para este fornecedor nesta parcela. Confira a despesa já lançada antes de salvar."
- Tela vazia diz o que vai aparecer ali: "Nenhuma despesa aguardando sua aprovação."

## Referências

- Painel público dos moradores: seguir o **Padrão Digital de Governo (gov.br)** em hierarquia e sobriedade, com as cores acima.
- Cadastros: telas Thymeleaf de lista e formulário com os mesmos fragmentos das demais telas. Nada de aparência de painel administrativo genérico.
