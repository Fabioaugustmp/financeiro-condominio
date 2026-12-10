package br.com.condominio.financeiro.comum;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marca um campo de formulário em reais. Aceita o valor como a pessoa digita ("1.234,56", "150,00",
 * "R$ 150,00" ou "150.00") e mostra de volta no formato brasileiro (FIN-095).
 */
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface ValorMonetario {}
