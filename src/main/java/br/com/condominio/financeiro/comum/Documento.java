package br.com.condominio.financeiro.comum;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** CPF ou CNPJ. Vazio é aceito. Veja {@link Documentos}. */
@Documented
@Constraint(validatedBy = DocumentoValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.METHOD})
@Retention(RetentionPolicy.RUNTIME)
public @interface Documento {

  String message() default "CPF ou CNPJ inválido.";

  Class<?>[] groups() default {};

  Class<? extends Payload>[] payload() default {};
}
