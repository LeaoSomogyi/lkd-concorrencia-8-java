package br.com.leaosomogyi.lkd.concorrencia.gateway;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Collections;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.resilience.annotation.ConcurrencyLimit;

import br.com.leaosomogyi.lkd.concorrencia.config.ResilienceConfig;
import br.com.leaosomogyi.lkd.concorrencia.support.Burst;

/** As duas formas de o {@code @ConcurrencyLimit} não fazer nada, sem erro nem aviso. */
class ConcurrencyLimitSelfInvocationTest {

    private static final int CALLERS = 3;

    @Test
    void throughTheProxyTheLimitHolds() throws Exception {
        try (var context = new AnnotationConfigApplicationContext(ResilienceConfig.class, OneAtATime.class)) {
            OneAtATime bean = context.getBean(OneAtATime.class);
            assertThat(AopUtils.isAopProxy(bean)).isTrue();

            assertThat(Collections.max(Burst.of(CALLERS, bean::limited))).isEqualTo(1);
        }
    }

    /** {@code callsItself()} chama {@code this.waitForAll()}: não passa pelo proxy, e as três entram juntas. */
    @Test
    void aCallFromInsideTheClassIgnoresTheLimit() throws Exception {
        try (var context = new AnnotationConfigApplicationContext(ResilienceConfig.class, OneAtATime.class)) {
            OneAtATime bean = context.getBean(OneAtATime.class);

            assertThat(Burst.of(CALLERS, bean::callsItself)).hasSize(CALLERS); // senão a barreira estouraria o prazo
        }
    }

    /** O {@code @EnableResilientMethods} não vem ligado pelo Boot. */
    @Test
    void withoutEnableResilientMethodsTheAnnotationDoesNothing() throws Exception {
        try (var context = new AnnotationConfigApplicationContext(OneAtATime.class)) {
            OneAtATime bean = context.getBean(OneAtATime.class);
            assertThat(AopUtils.isAopProxy(bean)).isFalse();

            assertThat(Burst.of(CALLERS, bean::waitForAll)).hasSize(CALLERS);
        }
    }

    static class OneAtATime {

        private final AtomicInteger running = new AtomicInteger();
        private final CyclicBarrier barrier = new CyclicBarrier(CALLERS);

        @ConcurrencyLimit(1)
        public int limited() throws Exception {
            int concurrent = running.incrementAndGet();
            try {
                Thread.sleep(50);
                return concurrent;
            } finally {
                running.decrementAndGet();
            }
        }

        /** Só termina quando TODAS as chamadas estão aqui dentro ao mesmo tempo: com o limite valendo, seria impossível. */
        @ConcurrencyLimit(1)
        public int waitForAll() throws Exception {
            return barrier.await(5, TimeUnit.SECONDS);
        }

        public int callsItself() throws Exception {
            return waitForAll();
        }
    }
}
