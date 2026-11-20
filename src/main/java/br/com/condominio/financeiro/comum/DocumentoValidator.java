package br.com.condominio.financeiro.comum;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

class DocumentoValidator implements ConstraintValidator<Documento, String> {

  @Override
  public boolean isValid(String valor, ConstraintValidatorContext contexto) {
    return Documentos.valido(valor);
  }
}
