package br.com.condominio.financeiro.comum;

import br.com.condominio.financeiro.usuario.Perfil;
import br.com.condominio.financeiro.usuario.VerificadorPerfil;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/** Rota só de teste: exige o perfil FINANCEIRO, para checar a tela de acesso negado. */
@Controller
class TesteAcessoNegadoController {

  private final VerificadorPerfil verificador;

  TesteAcessoNegadoController(VerificadorPerfil verificador) {
    this.verificador = verificador;
  }

  @GetMapping("/teste/acesso-negado")
  String tentar() {
    verificador.exigir(Perfil.FINANCEIRO);
    return "inicio";
  }
}
