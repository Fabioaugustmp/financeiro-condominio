package br.com.condominio.financeiro.dev;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Vitrine dos fragmentos visuais, só no perfil local. Não existe em produção: a rota não é
 * registrada fora do perfil local.
 */
@Controller
@Profile("local")
class ComponentesController {

  @GetMapping("/dev/componentes")
  String componentes(Model modelo) {
    modelo.addAttribute("cabecalhos", List.of("Fornecedor", "Categoria", "Valor", "Status"));
    modelo.addAttribute(
        "linhas",
        List.of(
            List.of("Guardia Serviços", "Mão de obra", "R$ 73.211,08", "Aguardando 1 de 2"),
            List.of("Otis Elevadores", "Manutenção", "R$ 2.136,26", "Aprovada"),
            List.of("Sicoob", "Tarifas bancárias", "R$ 19,90", "Conciliada")));
    modelo.addAttribute("numericas", List.of(2));
    modelo.addAttribute("valorPrevisto", new BigDecimal("193074.81"));
    modelo.addAttribute("menuAtivo", "componentes");
    return "dev/componentes";
  }
}
