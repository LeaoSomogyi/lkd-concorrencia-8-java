package br.com.leaosomogyi.lkd.concorrencia.concurrency;

import java.util.Map;
import java.util.concurrent.Callable;

import org.slf4j.MDC;

/**
 * Leva o MDC (e com ele o correlation id) para a thread de uma tarefa paralela. O {@link MDC} é um {@code ThreadLocal}: sem
 * isto, a tarefa roda sem o id, e a linha de log dela não se liga a requisição nenhuma.
 * <p>
 * No .NET não existe este arquivo: o {@code AsyncLocal} acompanha o {@code await}, o {@code Task.Run} e o {@code Task.WhenAll}.
 */
public final class MdcPropagation {

    private MdcPropagation() {
    }

    /** Copia o MDC AGORA, na thread de quem chama; a tarefa devolvida o repõe na thread em que rodar e limpa no fim. */
    public static <T> Callable<T> wrap(Callable<T> task) {
        Map<String, String> context = MDC.getCopyOfContextMap();
        return () -> {
            if (context != null) { // null = MDC nunca usado nesta thread
                MDC.setContextMap(context);
            }
            try {
                return task.call();
            } finally {
                MDC.clear(); // indispensável se a thread voltar para um pool; inofensivo se ela morrer aqui
            }
        };
    }
}
