package br.com.condominio.financeiro.navegacao;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Página Cadastros: atalhos para cada cadastro e, para quem pode, a administração (FIN-091). */
@Controller
class CadastrosController {

  private final MenuAtual menuAtual;

  CadastrosController(MenuAtual menuAtual) {
    this.menuAtual = menuAtual;
  }

  @GetMapping("/cadastros")
  String cadastros(Model modelo) {
    MenuVisivel menu = menuAtual.visivel();
    modelo.addAttribute("menuAtivo", "cadastros");
    modelo.addAttribute("cadastros", menu.cadastros());
    modelo.addAttribute("administracao", menu.administracao());
    return "cadastros/index";
  }
}
