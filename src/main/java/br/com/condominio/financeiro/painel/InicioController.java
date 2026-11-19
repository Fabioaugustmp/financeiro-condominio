package br.com.condominio.financeiro.painel;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Página inicial. O painel com as pendências de cada perfil entra na fase 6 (FIN-062). */
@Controller
class InicioController {

  @GetMapping("/")
  String inicio(Model modelo) {
    modelo.addAttribute("menuAtivo", "inicio");
    return "inicio";
  }
}
