package br.com.leaosomogyi.lkd.concorrencia.concurrency;

/**
 * A espera foi interrompida antes do fim. No .NET: {@code OperationCanceledException}.
 * <p>
 * A {@link InterruptedException} é verificada e apaga a marca de interrupção ao ser lançada. Quem a captura e segue em
 * frente esconde o cancelamento de todo o resto da pilha; por isso o único jeito de criar esta exceção repõe a marca.
 */
public class WaitInterruptedException extends RuntimeException {

    private WaitInterruptedException(InterruptedException cause) {
        super("The wait was interrupted.", cause);
    }

    public static WaitInterruptedException restoringTheFlag(InterruptedException cause) {
        Thread.currentThread().interrupt();
        return new WaitInterruptedException(cause);
    }
}
