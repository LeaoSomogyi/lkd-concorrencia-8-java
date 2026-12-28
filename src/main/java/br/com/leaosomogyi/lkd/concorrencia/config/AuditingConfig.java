package br.com.leaosomogyi.lkd.concorrencia.config;

import java.time.Clock;
import java.time.ZoneOffset;
import java.util.Optional;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.data.mongodb.config.EnableMongoAuditing;

/**
 * Liga {@code @CreatedDate} e {@code @LastModifiedDate}. No .NET não há equivalente: o repository atribui
 * {@code CreatedAt} e {@code UpdatedAt} a partir de um {@code TimeProvider}.
 * <p>
 * PEGADINHA: não ponha {@code @EnableMongoAuditing} na classe {@code *Application}. Os testes de fatia
 * ({@code @WebMvcTest}) partem dela e tentariam montar a auditoria sem o {@code MongoMappingContext}, que não existe na fatia.
 */
@Configuration(proxyBeanMethods = false)
@EnableMongoAuditing(dateTimeProviderRef = "auditingDateTimeProvider")
public class AuditingConfig {

    /**
     * O relógio do app, em passos de 1 ms. O BSON date só guarda milissegundos: sem isso, o {@code createdAt} do POST sairia
     * com mais casas do que o do GET. É um bean para que os testes possam fixar a hora.
     */
    @Bean
    Clock clock() {
        return Clock.tickMillis(ZoneOffset.UTC);
    }

    @Bean
    DateTimeProvider auditingDateTimeProvider(Clock clock) {
        return () -> Optional.of(clock.instant());
    }
}
