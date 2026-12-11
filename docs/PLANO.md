# Plano de ação

Nove fases, de FIN-001 a FIN-090. Cada fase termina quando o critério de pronto, no fim da fase em `docs/BACKLOG.md`, é demonstrado com os dados reais de `dados/`. A base do sistema é a fonte da verdade, mas a planilha FinRPP continua viva como espelho: tudo o que for criado ou alterado no sistema aparece nela (`docs/ESPELHO_PLANILHA.md`). Até a virada (FIN-090), o espelho grava só numa cópia, e os formulários seguem alimentando a planilha real.

Login, SSO e as demais proteções de segurança foram deixados para a fase 7, para priorizar as entregas de negócio. Até lá, o sistema roda só localmente, com um seletor de usuário no lugar do login, e não pode ser publicado na internet.

| Fase | Objetivo | Tasks | Tamanho estimado |
| --- | --- | --- | --- |
| 0. Base | Projeto Spring Boot 4 com Gradle, configuração leve, ambiente local, layout, usuários com seletor provisório, permissões por perfil | FIN-001 a FIN-010 e FIN-080 | 1 a 2 semanas |
| 1. Cadastros e carga | Categorias, fornecedores, contas, contratos, orçamento, alçadas, usuários; carga dos CSVs | FIN-011 a FIN-022 | 2 semanas |
| 2. Despesas e migração | Despesa, comprovantes, regras de bloqueio e alerta, telas, migração das 553 linhas | FIN-023 a FIN-038 | 3 semanas |
| 3. Aprovação e pagamento | Alçadas, segregação, fila de aprovação, pagamento, e-mails | FIN-039 a FIN-045 | 2 semanas |
| 4. Entradas e extrato | Entradas, transferências, parser OFX, importação, conciliação | FIN-046 a FIN-054 | 2 semanas |
| 5. Fechamento e auditoria | Checklist, fechar e assinar, bloqueio, estorno, histórico, lembretes | FIN-055 a FIN-061 | 2 semanas |
| 6. Painéis e relatórios | Início, relatórios, exportação, painel público, acessibilidade | FIN-062 a FIN-068 | 2 semanas |
| 7. Segurança e acesso | Login Google, rotas protegidas, CSRF, URL assinada, revisão de segurança | FIN-074 a FIN-079 | 1 a 2 semanas |
| 8. Implantação | S3, imagem, deploy, backup, manual, mês em paralelo | FIN-069 a FIN-073 | 2 semanas + 1 mês de operação |
| 9. Visual | Telas do Stitch convertidas em Thymeleaf: menu agrupado, Início, A aprovar, ficha, nova despesa, conciliação, fechamento, espelho, painel público | FIN-091 a FIN-099 | 2 a 3 semanas |

Os prazos supõem algumas horas de trabalho por dia, com o Claude Code programando e você revisando cada fase. Servem para ordem de grandeza, não como compromisso.

## Como conduzir cada fase

1. Peça ao Claude Code: "Inicie a fase N: liste as tasks, a ordem e o que você vai precisar de mim."
2. Revise a lista e aprove.
3. A cada task concluída, confira o critério de aceite (ele mostra como).
4. No fim da fase, confira o "Pronto da fase" do BACKLOG com os dados reais.
5. Só então passe para a próxima.

## O que depende de você

| Quando | O quê |
| --- | --- |
| Fase 0 | Ter Docker Desktop (com WSL 2) e Git instalados. Java e Gradle não são necessários na máquina |
| Fase 2 | Fazer uma cópia da planilha FinRPP para testes e autorizar o acesso do sistema a ela (FIN-081; é uma autorização de integração, não o login de usuários) |
| Antes da fase 2 | Gerar as telas no Stitch (`docs/design/PEDIDOS_STITCH.md`) e trocar a cor de destaque do DESIGN.md, se houver cor do condomínio |
| Fase 4 | Baixar um extrato OFX real do Sicoob para teste (fica fora do repositório) |
| Fase 3 e 4 | Responder os três pontos da seção 8 do ESPELHO_PLANILHA (caixa pequeno, transferências Mercado Pago, poupança) |
| Fase 5 | Definir quem será o REVISOR |
| Fase 7 | Criar as credenciais OAuth do Google (o README explica) e definir o e-mail do primeiro FINANCEIRO |
| Fase 8 | Fechar os formulários Google na virada (FIN-090). Escolher o provedor de hospedagem e o domínio; aprovar em assembleia as alçadas e o painel público |
