package br.com.leaosomogyi.lkd.concorrencia.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.resilience.annotation.EnableResilientMethods;

/**
 * Liga o {@code @ConcurrencyLimit} (e o {@code @Retryable}), que desde o Spring Framework 7 vêm no próprio framework. O Boot
 * NÃO liga sozinho: sem esta classe, a anotação do {@code LabelPrinter} vira enfeite, sem erro nem aviso.
 */
@Configuration(proxyBeanMethods = false)
@EnableResilientMethods
public class ResilienceConfig {
}
