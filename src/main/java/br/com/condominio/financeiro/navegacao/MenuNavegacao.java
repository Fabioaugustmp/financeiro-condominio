package br.com.condominio.financeiro.navegacao;

import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.Perfil;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Monta o menu do usuário atual (FIN-091). Cada link aparece só para os perfis que podem usar a
 * tela, pela mesma matriz de {@link Acao} que os serviços verificam. Esconder o link não é
 * segurança: a rota continua protegida no SegurancaConfig e no serviço.
 */
@Component
public class MenuNavegacao {

  private static final ItemMenu INICIO = ItemMenu.de("Início", "/", "inicio");
  private static final ItemMenu DESPESAS =
      ItemMenu.de("Lista de despesas", "/despesas", "despesas").curto("Despesas");
  private static final ItemMenu NOVA_DESPESA =
      ItemMenu.de("Nova despesa", "/despesas/nova", "nova-despesa").curto("Nova");
  private static final ItemMenu A_APROVAR =
      ItemMenu.de("A aprovar", "/a-aprovar", "a-aprovar").curto("Aprovar");
  private static final ItemMenu A_PAGAR =
      ItemMenu.de("A pagar", "/a-pagar", "a-pagar").curto("Pagar");
  private static final ItemMenu ALERTAS = ItemMenu.de("Alertas", "/alertas", "alertas");
  private static final ItemMenu EXTRATO = ItemMenu.de("Extrato", "/extrato", "extrato");
  private static final ItemMenu CONCILIACAO =
      ItemMenu.de("Conciliação", "/conciliacao", "conciliacao").curto("Conciliar");
  private static final ItemMenu ENTRADAS = ItemMenu.de("Entradas", "/entradas", "entradas");
  private static final ItemMenu TRANSFERENCIAS =
      ItemMenu.de("Transferências", "/transferencias", "transferencias");
  private static final ItemMenu FECHAMENTO = ItemMenu.de("Fechamento", "/fechamento", "fechamento");
  private static final ItemMenu RELATORIOS = ItemMenu.de("Relatórios", "/relatorios", "relatorios");

  private static final ItemMenu CATEGORIAS =
      ItemMenu.de("Categorias", "/cadastros/categorias", "categorias");
  private static final ItemMenu FORNECEDORES =
      ItemMenu.de("Fornecedores", "/cadastros/fornecedores", "fornecedores");
  private static final ItemMenu CONTAS = ItemMenu.de("Contas", "/cadastros/contas", "contas");
  private static final ItemMenu CONTRATOS =
      ItemMenu.de("Contratos", "/cadastros/contratos", "contratos");
  private static final ItemMenu ORCAMENTO =
      ItemMenu.de("Orçamento", "/cadastros/orcamento", "orcamento");
  private static final ItemMenu ALCADA = ItemMenu.de("Alçada", "/cadastros/alcada", "alcada");
  private static final ItemMenu USUARIOS =
      ItemMenu.de("Usuários", "/cadastros/usuarios", "usuarios");
  private static final ItemMenu ESPELHO = ItemMenu.de("Espelho na planilha", "/espelho", "espelho");
  private static final ItemMenu CARGA = ItemMenu.de("Carga inicial", "/admin/carga", "carga");
  private static final ItemMenu COMPONENTES =
      ItemMenu.de("Componentes", "/dev/componentes", "componentes");

  /** Link único do menu lateral para a página Cadastros; ativo em qualquer tela de cadastro. */
  private static final ItemMenu CADASTROS =
      ItemMenu.de(
          "Cadastros",
          "/cadastros",
          "cadastros",
          "categorias",
          "fornecedores",
          "contas",
          "contratos",
          "orcamento",
          "alcada",
          "usuarios",
          "espelho",
          "carga",
          "componentes");

  /** Ordem de preferência dos atalhos do celular, depois do Início. */
  private static final List<ItemMenu> PRIORIDADE_ATALHOS =
      List.of(NOVA_DESPESA, A_APROVAR, A_PAGAR, CONCILIACAO, FECHAMENTO, DESPESAS, RELATORIOS);

  private static final int ATALHOS_NO_CELULAR = 4;

  private final boolean localAtivo;

  public MenuNavegacao(Environment ambiente) {
    this.localAtivo = ambiente.acceptsProfiles(Profiles.of("local"));
  }

  /** Menu para o perfil informado. Sem perfil (ninguém logado), menu vazio. */
  public MenuVisivel para(Perfil perfil) {
    if (perfil == null) {
      return MenuVisivel.VAZIO;
    }
    Predicate<ItemMenu> pode = item -> permitido(item, perfil);

    List<GrupoMenu> grupos = new ArrayList<>();
    adicionar(grupos, null, pode, INICIO);
    adicionar(grupos, "Despesas", pode, DESPESAS, NOVA_DESPESA, A_APROVAR, A_PAGAR, ALERTAS);
    adicionar(grupos, "Banco", pode, EXTRATO, CONCILIACAO, ENTRADAS, TRANSFERENCIAS);
    adicionar(grupos, "Prestação de contas", pode, FECHAMENTO, RELATORIOS);
    adicionar(grupos, null, pode, CADASTROS);

    List<ItemMenu> atalhos = new ArrayList<>();
    atalhos.add(INICIO);
    for (ItemMenu item : PRIORIDADE_ATALHOS) {
      if (atalhos.size() == ATALHOS_NO_CELULAR) {
        break;
      }
      if (pode.test(item)) {
        atalhos.add(item);
      }
    }

    return new MenuVisivel(
        List.copyOf(grupos),
        List.copyOf(atalhos),
        filtrar(pode, CATEGORIAS, FORNECEDORES, CONTAS, CONTRATOS, ORCAMENTO, ALCADA),
        filtrar(pode, USUARIOS, ESPELHO, CARGA, COMPONENTES));
  }

  private boolean permitido(ItemMenu item, Perfil perfil) {
    if (item == NOVA_DESPESA) {
      return pode(Acao.LANCAR_DESPESA, perfil);
    }
    if (item == A_APROVAR) {
      return pode(Acao.APROVAR_DESPESA, perfil);
    }
    if (item == A_PAGAR) {
      return pode(Acao.MARCAR_DESPESA_PAGA, perfil);
    }
    if (item == EXTRATO) {
      return pode(Acao.IMPORTAR_EXTRATO, perfil);
    }
    if (item == CONCILIACAO) {
      return pode(Acao.CONCILIAR, perfil);
    }
    if (item == FECHAMENTO) {
      return pode(Acao.FECHAR_MES, perfil) || pode(Acao.ASSINAR_FECHAMENTO, perfil);
    }
    if (item == RELATORIOS) {
      return pode(Acao.VER_RELATORIOS, perfil);
    }
    if (item == USUARIOS || item == ESPELHO || item == CARGA) {
      return pode(Acao.EDITAR_CADASTROS, perfil);
    }
    if (item == COMPONENTES) {
      return localAtivo;
    }
    return true;
  }

  private static boolean pode(Acao acao, Perfil perfil) {
    return acao.perfisPermitidos().contains(perfil);
  }

  private static void adicionar(
      List<GrupoMenu> grupos, String rotulo, Predicate<ItemMenu> pode, ItemMenu... itens) {
    List<ItemMenu> visiveis = filtrar(pode, itens);
    if (!visiveis.isEmpty()) {
      grupos.add(new GrupoMenu(rotulo, visiveis));
    }
  }

  private static List<ItemMenu> filtrar(Predicate<ItemMenu> pode, ItemMenu... itens) {
    List<ItemMenu> visiveis = new ArrayList<>();
    for (ItemMenu item : itens) {
      if (pode.test(item)) {
        visiveis.add(item);
      }
    }
    return List.copyOf(visiveis);
  }
}
