package br.com.condominio.financeiro.painel;

import br.com.condominio.financeiro.espelho.EspelhoPainelService;
import br.com.condominio.financeiro.usuario.Acao;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Página inicial. O painel completo com pendências por perfil entra na fase 6 (FIN-062). */
@Controller
class InicioController {

  private final EspelhoPainelService espelhoService;
  private final VerificadorPerfil verificador;

  InicioController(EspelhoPainelService espelhoService, VerificadorPerfil verificador) {
    this.espelhoService = espelhoService;
    this.verificador = verificador;
  }

  @GetMapping("/")
  String inicio(Model modelo) {
    if (verificador.pode(Acao.EDITAR_CADASTROS)) {
      modelo.addAttribute("errosEspelho", espelhoService.contarEventosComErro());
    } else {
      modelo.addAttribute("errosEspelho", 0L);
    }
    modelo.addAttribute("menuAtivo", "inicio");
    return "inicio";
  }
}
