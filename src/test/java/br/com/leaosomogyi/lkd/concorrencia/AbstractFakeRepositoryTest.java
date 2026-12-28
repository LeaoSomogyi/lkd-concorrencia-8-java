package br.com.leaosomogyi.lkd.concorrencia;

import java.time.Clock;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.test.context.bean.override.convention.TestBean;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import br.com.leaosomogyi.lkd.concorrencia.config.IndexInitializer;
import br.com.leaosomogyi.lkd.concorrencia.repository.InMemoryProductRepository;
import br.com.leaosomogyi.lkd.concorrencia.repository.ProductRepository;
import br.com.leaosomogyi.lkd.concorrencia.support.MutableClock;

/**
 * Sem Mongo no ar. O repository é trocado por um fake em memória e o relógio fica parado ({@code @TestBean}). O
 * {@link IndexInitializer} vira um mock: {@code @SpringBootTest} executa os {@code ApplicationRunner}, e o de verdade tentaria
 * conectar no banco. Subclasses com a mesma configuração compartilham o contexto.
 */
public abstract class AbstractFakeRepositoryTest {

    protected static final MutableClock CLOCK = new MutableClock();
    protected static final InMemoryProductRepository REPOSITORY = new InMemoryProductRepository(CLOCK);

    @TestBean(name = "productRepository", methodName = "inMemoryRepository")
    ProductRepository productRepository;

    @TestBean(name = "clock", methodName = "stoppedClock")
    Clock clock;

    @MockitoBean
    IndexInitializer indexInitializer;

    static ProductRepository inMemoryRepository() {
        return REPOSITORY.asRepository();
    }

    static Clock stoppedClock() {
        return CLOCK;
    }

    @BeforeEach
    void reset() {
        REPOSITORY.clear();
        CLOCK.reset();
    }
}
