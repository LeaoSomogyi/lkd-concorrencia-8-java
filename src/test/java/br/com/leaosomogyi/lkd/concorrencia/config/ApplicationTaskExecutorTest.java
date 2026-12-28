package br.com.leaosomogyi.lkd.concorrencia.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.core.task.SimpleAsyncTaskExecutor;

import br.com.leaosomogyi.lkd.concorrencia.AbstractApplicationTest;

/** Por que o executor do {@code SupplierFanOut} não é um bean: ele tomaria o lugar do executor do Boot, em silêncio. */
class ApplicationTaskExecutorTest extends AbstractApplicationTest {

    private static final String BOOT_EXECUTOR = "applicationTaskExecutor";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(TaskExecutionAutoConfiguration.class))
            .withPropertyValues("spring.threads.virtual.enabled=true");

    @Autowired
    ApplicationContext application;

    /** {@code SimpleAsyncTaskExecutor}: uma thread nova por tarefa, que com a propriedade ligada é virtual. */
    @Test
    void theExecutorOfBootIsStillThere() {
        assertThat(application.getBean(BOOT_EXECUTOR)).isInstanceOf(SimpleAsyncTaskExecutor.class);
    }

    @Test
    void anExecutorBeanMakesItDisappear() {
        runner.run(context -> assertThat(context).hasBean(BOOT_EXECUTOR));
        runner.withBean("fanOutExecutor", ExecutorService.class, Executors::newVirtualThreadPerTaskExecutor)
                .run(context -> {
                    assertThat(context).hasNotFailed().doesNotHaveBean(BOOT_EXECUTOR);
                    assertThat(context).hasSingleBean(Executor.class);
                });
    }
}
