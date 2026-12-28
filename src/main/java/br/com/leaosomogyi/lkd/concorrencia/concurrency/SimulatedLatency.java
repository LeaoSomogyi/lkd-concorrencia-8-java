package br.com.leaosomogyi.lkd.concorrencia.concurrency;

import org.springframework.stereotype.Component;

/**
 * Toda espera simulada do projeto passa por aqui: faz o papel da chamada a outro serviço, que não existe.
 * <p>
 * O código é o mesmo de sempre, um {@link Thread#sleep(long)}. O que muda é a thread: numa virtual thread, o {@code sleep}
 * desmonta a requisição da thread do sistema operacional, que vai atender outra; numa thread de plataforma, ela fica presa.
 * Este arquivo não sabe em qual das duas está, e esse é o ponto do post.
 * <p>
 * No .NET o código muda: {@code await Task.Delay(ms, ct)}, e {@code async} em todos os métodos até o controller.
 */
@Component
public class SimulatedLatency {

    /** @throws WaitInterruptedException se a thread for interrompida (é assim que o Java cancela uma tarefa) */
    public void await(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            throw WaitInterruptedException.restoringTheFlag(ex);
        }
    }
}
