package br.com.condominio.financeiro.comum;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.servlet.ModelAndView;

/** Telas de erro com mensagem em português, no padrão do DESIGN.md. */
@ControllerAdvice
class TratadorDeErros {

  @ExceptionHandler(AcessoNegadoException.class)
  ModelAndView acessoNegado() {
    ModelAndView modelo = new ModelAndView("erro/acesso-negado");
    modelo.setStatus(HttpStatus.FORBIDDEN);
    return modelo;
  }

  @ExceptionHandler(RegistroNaoEncontradoException.class)
  ModelAndView naoEncontrado(RegistroNaoEncontradoException e) {
    ModelAndView modelo = new ModelAndView("erro/nao-encontrado");
    modelo.addObject("mensagem", e.getMessage());
    modelo.setStatus(HttpStatus.NOT_FOUND);
    return modelo;
  }
}
