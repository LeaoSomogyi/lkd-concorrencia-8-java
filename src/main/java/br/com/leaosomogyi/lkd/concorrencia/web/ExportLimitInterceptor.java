package br.com.leaosomogyi.lkd.concorrencia.web;

import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import br.com.leaosomogyi.lkd.concorrencia.concurrency.WaitInterruptedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Limite na porta do {@code GET /api/products/export}: 2 rodando, 2 na fila (por ordem de chegada) e, daí em diante, 503 na hora.
 * <p>
 * É a peça que o Spring não tem pronta. O {@code @ConcurrencyLimit} espera (sem limite de fila ou com prazo) ou rejeita na hora
 * ({@code policy = REJECT}), mas não tem "até M na fila". No .NET é configuração: {@code AddConcurrencyLimiter} com
 * {@code PermitLimit} e {@code QueueLimit}.
 * <p>
 * Registrado só nesta rota em {@link br.com.leaosomogyi.lkd.concorrencia.config.WebConfig}.
 */
@Component
public class ExportLimitInterceptor implements HandlerInterceptor {

    static final int MAX_RUNNING = 2;
    static final int MAX_WAITING = 2;

    /** O MVC atende o HEAD com o método do GET, então ele também roda o relatório. */
    private static final Set<String> EXPORT_METHODS = Set.of("GET", "HEAD");
    private static final String ACQUIRED = ExportLimitInterceptor.class.getName() + ".acquired";

    private final Semaphore slots = new Semaphore(MAX_RUNNING, true); // true = fila por ordem de chegada
    private final AtomicInteger waiting = new AtomicInteger();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // O caminho é o mesmo para PUT e DELETE /api/products/{id} com id "export": esses não são exportação.
        if (!EXPORT_METHODS.contains(request.getMethod())) {
            return true;
        }
        try {
            enter();
        } catch (InterruptedException ex) {
            throw WaitInterruptedException.restoringTheFlag(ex);
        }
        request.setAttribute(ACQUIRED, Boolean.TRUE);
        return true;
    }

    private void enter() throws InterruptedException {
        // tryAcquire() sem prazo fura a fila mesmo num semáforo justo; a versão com prazo, ainda que zero, a respeita.
        if (slots.tryAcquire(0, TimeUnit.SECONDS)) {
            return;
        }
        try {
            if (waiting.incrementAndGet() > MAX_WAITING) {
                throw new ExportBusyException();
            }
            slots.acquire();
        } finally {
            waiting.decrementAndGet();
        }
    }

    /** A vaga volta aqui, e não no {@code postHandle}, que é pulado quando o controller lança exceção. */
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        if (request.getAttribute(ACQUIRED) != null) {
            request.removeAttribute(ACQUIRED);
            slots.release();
        }
    }
}
