# Manual de operação — Controle Financeiro do Condomínio

Este manual cobre a operação mensal completa do sistema em produção. Seguindo estes passos, o responsável financeiro consegue cadastrar usuários, operar o mês, conciliar o extrato, responder alertas, fechar e assinar a prestação de contas, ajustar alçadas e executar backup/restauração do banco.

---

## 1. Perfis e segregação de funções

O sistema separa quem lança, quem aprova, quem fecha e quem revisa:

| Perfil | O que faz | O que **não** pode fazer |
| --- | --- | --- |
| **Administrador (`ADMIN`)** | Cadastra e desativa usuários, define/redefine senhas, mantém cadastros básicos, acompanha espelho e relatórios. | Não lança despesas, não aprova despesas, não fecha nem assina o mês. |
| **Lançador (`LANCADOR`)** | Lança despesas, entradas e transferências; marca despesas aprovadas como pagas e anexa o comprovante de pagamento. | Não aprova despesas, não concilia extrato, não fecha nem assina o mês. |
| **Financeiro (`FINANCEIRO`)** | Aprova despesas dentro da alçada, importa extratos OFX, faz a conciliação bancária, confere alertas, fecha o mês e gerencia cadastros/usuários. | Não assina o fechamento que ele mesmo fechou; não aprova despesa lançada por ele mesmo. |
| **Síndico (`SINDICO`)** | Aprova despesas na sua alçada (e segunda aprovação nas despesas acima do teto), consulta alertas e relatórios. | Não fecha nem assina o mês. |
| **Conselho / Revisor (`REVISOR`)** | Revisa o fechamento do mês, consulta relatórios e alertas e **assina** o mês fechado (publicando-o na transparência). | Não lança, não aprova despesas nem fecha o mês. |

---

## 2. Primeiro acesso e cadastro de usuários

### 2.1 Primeiro administrador
Na primeira subida em produção, o sistema cria automaticamente o primeiro usuário `ADMIN` quando as variáveis de ambiente `APP_ADMIN_EMAIL` e `APP_ADMIN_SENHA` estiverem preenchidas no servidor (ver `.env.example`).

1. Acesse `/login` e entre com o e-mail e a senha configurados.
2. Após criar os usuários definitivos, recomenda-se trocar a senha inicial em **Senha** (`/minha-senha`) ou remover `APP_ADMIN_SENHA` das variáveis de ambiente.

### 2.2 Cadastrar ou alterar usuários
Disponível para `ADMIN` e `FINANCEIRO`:

1. Abra **Cadastros → Usuários** (`/cadastros/usuarios`).
2. Clique em **Novo usuário** e preencha:
   - **Nome** completo;
   - **E-mail** (usado no login por senha e, se habilitado, no botão *Entrar com Google*);
   - **Perfil** (`LANCADOR`, `FINANCEIRO`, `SINDICO`, `REVISOR` ou `ADMIN`);
   - **Senha inicial** (mínimo de 8 caracteres) — obrigatória quando o usuário entra com e-mail e senha.
3. Clique em **Salvar**.
4. Para trocar a senha de alguém que esqueceu o acesso, abra o cadastro do usuário, informe a nova senha e salve. O próprio usuário também pode trocar sua senha a qualquer momento em **Senha** (`/minha-senha`).
5. Para revogar o acesso de alguém que saiu do cargo, clique em **Desativar**. O histórico de aprovações e lançamentos é preservado (usuários nunca são apagados). O sistema impede desativar o último `FINANCEIRO` ou o último `ADMIN` ativo.

> **Login com Google (opcional):** se `GOOGLE_CLIENT_ID` e `GOOGLE_CLIENT_SECRET` estiverem configurados no servidor, o botão **Entrar com Google** aparece automaticamente em `/login`. Apenas e-mails previamente cadastrados e ativos conseguem entrar; qualquer outro e-mail recebe a tela *Acesso não liberado*.

---

## 3. Fluxo mensal de despesas, entradas e transferências

### 3.1 Lançar e pagar despesas (`LANCADOR`)
1. Em **Nova despesa** (`/despesas/nova`), informe competência, categoria, fornecedor, conta de origem, valor, vencimento, descrição e anexe o boleto/nota fiscal (PDF, JPG, PNG ou HEIC até 10 MB).
2. Ao salvar, o sistema avalia automaticamente a alçada vigente:
   - Despesas dentro do fluxo de aprovação entram na fila **A aprovar** (`/a-aprovar`).
   - O `FINANCEIRO` ou `SINDICO` (conforme a faixa de valor e a regra de dupla aprovação) aprova ou recusa a despesa em **A aprovar**.
3. Depois de aprovada, a despesa aparece em **A pagar** (`/a-pagar`).
4. Efetue o pagamento no banco, volte em **A pagar**, informe a data do pagamento e anexe o **comprovante de pagamento**.

### 3.2 Registrar entradas e transferências (`LANCADOR`)
- **Entradas** (`/entradas`): registre receitas do mês (taxa condominial, fundo de reserva, rendimentos, reembolsos) informando conta, data, competência e valor.
- **Transferências** (`/transferencias`): registre movimentações entre contas do próprio condomínio (ex.: Conta Corrente → Fundo de Reserva ou Aplicação). Transferências não entram como despesa nem como receita nos totais do mês.

---

## 4. Importar extrato bancário (OFX) e conciliar (`FINANCEIRO`)

Faça este passo ao menos uma vez por semana e obrigatoriamente antes de fechar o mês.

1. Exporte o extrato do banco no formato **OFX** para cada conta ativa do condomínio.
2. Abra **Extrato** (`/extrato`), escolha a **Conta**, selecione o arquivo `.ofx` e clique em **Importar**.
   - Reimportar um período sobreposto é seguro: o sistema ignora lançamentos já importados pelo identificador único (`FITID`) do banco.
3. Abra **Conciliação** (`/conciliacao`) e filtre pela conta e pelo mês.
4. O sistema sugere automaticamente o vínculo de movimentos do extrato com despesas pagas, entradas e transferências por valor e proximidade de data:
   - **Sugestão única:** confira e confirme o vínculo.
   - **Mais de um candidato (ambíguo):** selecione manualmente o lançamento correto.
   - **Tarifa bancária sem lançamento:** use a ação rápida **Lançar tarifa** para registrar a tarifa na categoria apropriada e conciliá-la em um passo.
   - **Movimento sem lançamento no sistema:** lance primeiro a despesa, entrada ou transferência correspondente e depois concilie.
5. Repita até zerar (ou justificar) os movimentos pendentes do mês.

---

## 5. Responder alertas (`FINANCEIRO`, `SINDICO`, `REVISOR`)

O sistema verifica automaticamente 10 regras de conferência (A01 a A10), como despesas sem comprovante, duplicidades, pagamento antes da aprovação, divergência de valor, estouro de orçamento, reajuste acima do índice do contrato, vencimento de contrato próximo e movimentação fora do padrão.

1. Abra **Alertas** (`/alertas`).
2. Para cada alerta aberto:
   - Se for um problema real (ex.: falta comprovante ou despesa duplicada), corrija a origem — na próxima avaliação o alerta deixa de ocorrer.
   - Se for uma situação legítima e explicada (ex.: manutenção emergencial aprovada em assembleia), clique em **Justificar / Aceitar** e escreva um motivo claro. A justificativa fica gravada no histórico para o Conselho Fiscal (`REVISOR`).

---

## 6. Fechar o mês e assinar a prestação de contas

### 6.1 Fechamento (`FINANCEIRO`)
1. Abra **Fechamento** (`/fechamento`) e selecione o mês desejado.
2. Revise a lista de pendências exibida automaticamente:
   - Despesas do mês pagas sem comprovante;
   - Movimentos do extrato ainda não conciliados;
   - Alertas críticos abertos sem justificativa;
   - Saldo final calculado de cada conta (conferir com o saldo do extrato bancário).
3. Confira os relatórios em **Relatórios** (`/relatorios`):
   - **Previsto x Realizado** (com exportação CSV e PDF);
   - **Fundo de Reserva**;
   - **Fornecedores e Contratos**.
4. Se o espelho da planilha Google FinRPP estiver ligado (`ESPELHO_MODO=ATIVO` ou `COPIA`), abra **Espelho** (`/espelho`) e rode a conferência para confirmar diferença zero entre o sistema e a planilha.
5. Quando tudo estiver conferido, clique em **Fechar mês**.
   - A partir desse momento o mês fica bloqueado para novos lançamentos ou edições (qualquer ajuste posterior deve ser feito por **estorno** registrado em mês aberto).

### 6.2 Revisão e assinatura (`REVISOR`)
1. O conselheiro entra com seu usuário `REVISOR` e acessa **Fechamento** (`/fechamento`), **Alertas** (`/alertas`) e **Relatórios** (`/relatorios`).
2. Confere os saldos, os comprovantes, as justificativas dos alertas e os totais por categoria.
3. Estando tudo certo, clica em **Assinar fechamento**.
   - O sistema grava a assinatura com data/hora e autor.
   - Automaticamente, o mês assinado passa a aparecer no **Painel Público de Transparência** (`/transparencia`).

### 6.3 Conferir o painel público (`/transparencia`)
1. Abra `/transparencia` em uma janela anônima (sem estar logado).
2. Selecione o mês recém-assinado e confirme:
   - Resumo financeiro, gráfico/tabela *Para onde vai o dinheiro*, *Previsto x Realizado* e lista de despesas aparecem corretamente;
   - Os comprovantes abrem pelo link assinado;
   - Nenhum nome de morador, CPF, dado bancário ou texto interno de alerta aparece na página (reembolsos a moradores aparecem como *"Reembolso a morador"*).

---

## 7. Trocar alçada de aprovação e atualizar orçamento/contratos

Disponível para `FINANCEIRO` (e `ADMIN` nos cadastros):

### 7.1 Trocar alçada de aprovação
1. Abra **Cadastros → Alçadas** (`/cadastros/alcadas`).
2. Clique em **Nova alçada** e informe:
   - **Teto de aprovação simples** (valor até o qual basta uma aprovação);
   - **Teto de aprovação dupla** (valor acima do qual exige duas aprovações ou deliberação de assembleia);
   - **Data de início de vigência** (e data de fim, se houver).
3. Salve. O histórico de alçadas anteriores é mantido para auditoria das despesas passadas; as novas despesas lançadas a partir da vigência usam automaticamente a nova regra.

### 7.2 Atualizar orçamento anual e contratos
- **Orçamento:** abra **Cadastros → Orçamentos** (`/cadastros/orcamentos`) no início de cada exercício aprovado em assembleia e cadastre o valor previsto mensal por categoria.
- **Contratos e fornecedores:** abra **Cadastros → Fornecedores** (`/cadastros/fornecedores`) para atualizar valores mensais, reajustes, índices e datas de vencimento dos contratos recorrentes.

---

## 8. Implantação, backup diário e restauração do PostgreSQL

### 8.1 Subida em produção
1. Copie `.env.example` para `.env` no servidor (nunca versione `.env`) e preencha todas as variáveis obrigatórias:
   - `CONDOMINIO_NOME`
   - `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`
   - `ARMAZENAMENTO_TIPO=s3` e `S3_ENDPOINT`, `S3_REGION`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`
   - `SEGURANCA_URL_SEGREDO` (gere com `openssl rand -base64 32`)
   - `APP_ADMIN_EMAIL`, `APP_ADMIN_SENHA`
   - `SPRING_MAIL_*` (SMTP de produção)
2. Suba com o Compose de produção (atrás de proxy reverso com HTTPS):
   ```bash
   docker compose -f compose.prod.yaml up -d --build
   ```
3. Verifique a saúde da aplicação:
   ```bash
   curl -fsS http://127.0.0.1:8080/actuator/health
   ```
   A resposta esperada é `{"status":"UP"}`. Todos os demais endpoints do Actuator ficam fechados em produção. Os logs saem em JSON estruturado (formato ECS) no `stdout` do contêiner, sem dados pessoais.

### 8.2 Backup diário do banco de dados
Agende um `cron` diário (ou use o backup automático do PostgreSQL gerenciado) executando `pg_dump` em formato customizado comprimido (`.dump`) e enviando a cópia para um bucket/local separado do servidor principal (retenção recomendada: 30 backups diários + 12 mensais):

```bash
export PGPASSWORD="$SPRING_DATASOURCE_PASSWORD"
ARQUIVO="financeiro-$(date +%Y-%m-%d).dump"

pg_dump \
  --host="$DB_HOST" \
  --port="${DB_PORT:-5432}" \
  --username="$SPRING_DATASOURCE_USERNAME" \
  --dbname="$POSTGRES_DB" \
  --format=custom \
  --no-owner \
  --no-acl \
  --file="/backups/$ARQUIVO"
```

> **Comprovantes no S3:** ative versionamento ou rotina de cópia do bucket S3 onde ficam os comprovantes. O banco guarda os metadados e o hash SHA-256 de cada arquivo; o conteúdo binário fica no bucket.

### 8.3 Procedimento de restauração (testar periodicamente em banco separado)
**Nunca** restaure diretamente sobre o banco de produção sem antes testar o arquivo `.dump` em um banco vazio separado:

1. Crie um banco vazio temporário para teste (ex.: `financeiro_teste_restore`):
   ```bash
   createdb --host="$DB_HOST" --username="$SPRING_DATASOURCE_USERNAME" financeiro_teste_restore
   ```
2. Restaure o arquivo de backup nesse banco:
   ```bash
   pg_restore \
     --host="$DB_HOST" \
     --port="${DB_PORT:-5432}" \
     --username="$SPRING_DATASOURCE_USERNAME" \
     --dbname="financeiro_teste_restore" \
     --clean \
     --if-exists \
     --no-owner \
     --no-acl \
     "/backups/financeiro-AAAA-MM-DD.dump"
   ```
3. Confira a integridade mínima dos dados restaurados:
   ```bash
   psql --host="$DB_HOST" --username="$SPRING_DATASOURCE_USERNAME" --dbname="financeiro_teste_restore" \
     -c "SELECT count(*) AS usuarios FROM usuario; SELECT count(*) AS despesas FROM despesa; SELECT competencia, situacao FROM fechamento ORDER BY competencia DESC LIMIT 3;"
   ```
4. Suba uma instância de teste da aplicação apontando `SPRING_DATASOURCE_URL` para `financeiro_teste_restore`, verifique `/actuator/health`, faça login e confira os totais do último mês fechado.
5. Somente após essa validação, se estiver recuperando de um incidente real em produção:
   - Pare o contêiner da aplicação (`docker compose -f compose.prod.yaml stop app`);
   - Execute o `pg_restore` no banco de produção;
   - Suba a aplicação novamente (`docker compose -f compose.prod.yaml start app`) e valide `/actuator/health` e o painel.
6. Remova o banco temporário de teste (`dropdb financeiro_teste_restore`).

---

## 9. Checklist rápido de fechamento mensal

- [ ] Todas as despesas do mês lançadas, aprovadas e pagas com comprovante anexado
- [ ] Todas as entradas e transferências do mês lançadas
- [ ] Extrato OFX de todas as contas importado até o último dia do mês
- [ ] Conciliação bancária sem movimentos pendentes sem explicação
- [ ] Alertas críticos resolvidos ou justificados
- [ ] Conferência do espelho FinRPP sem divergências (quando ativo)
- [ ] Mês fechado pelo `FINANCEIRO`
- [ ] Mês revisado e assinado pelo `REVISOR`
- [ ] Painel público `/transparencia` conferido sem login
