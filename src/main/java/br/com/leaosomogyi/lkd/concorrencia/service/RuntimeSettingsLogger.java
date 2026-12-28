package br.com.leaosomogyi.lkd.concorrencia.service;

import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.thread.Threading;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Loga no startup o modo de concorrência, o heap máximo e os coletores. Desde o post #5 o {@code Dockerfile} fixa o G1
 * ({@code -XX:+UseG1GC}): com 2 CPUs e 1 GB, a JVM escolheria o SerialGC sozinha (achado do post #4). O CI confere
 * as duas linhas.
 */
@Component
public class RuntimeSettingsLogger {

    private static final Logger log = LoggerFactory.getLogger(RuntimeSettingsLogger.class);

    private final Environment environment;

    public RuntimeSettingsLogger(Environment environment) {
        this.environment = environment;
    }

    /** {@link Threading} é a mesma pergunta que as autoconfigurações do Boot fazem (Tomcat, executor de tarefas...). */
    @EventListener(ApplicationReadyEvent.class)
    public void logConcurrencyMode() {
        log.info("Modo de concorrência: {}", Threading.VIRTUAL.isActive(environment) ? "virtual" : "platform");
    }

    @EventListener(ApplicationReadyEvent.class)
    public void logMemorySettings() {
        String collectors = ManagementFactory.getGarbageCollectorMXBeans().stream()
                .map(GarbageCollectorMXBean::getName)
                .collect(Collectors.joining(", "));
        long maxHeap = Runtime.getRuntime().maxMemory();
        log.info("Memory: max heap = {} bytes ({} MiB), GC = [{}], availableProcessors = {}",
                maxHeap, maxHeap / (1024 * 1024), collectors, Runtime.getRuntime().availableProcessors());
    }
}
