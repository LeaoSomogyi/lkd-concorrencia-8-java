package br.com.leaosomogyi.lkd.concorrencia.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** {@code GET /api/concurrency/threads}: a thread da requisição antes e depois de uma espera de 50 ms. */
public record ThreadsResponse(
        @Schema(example = "spring-boot-4") String stack,
        @Schema(allowableValues = {"virtual", "platform"}) String mode,
        ThreadSnapshot before,
        ThreadSnapshot after,
        @Schema(description = "before.threadId == after.threadId. No Java, sempre true") boolean sameThread) {

    /**
     * @param carrier a thread do sistema operacional que carrega a virtual thread; {@code null} em thread de plataforma
     */
    public record ThreadSnapshot(
            @Schema(example = "61") long threadId,
            boolean virtual,
            @Schema(example = "ForkJoinPool-1-worker-1") String carrier) {

        /**
         * O Java esconde o carrier de propósito, e não há API pública para ele. O {@code toString()} o mostra, depois do
         * {@code @}: {@code VirtualThread[#61,tomcat-handler-0]/runnable@ForkJoinPool-1-worker-1}. O formato não é
         * contrato: isto existe só para o post, não copie para produção.
         */
        public static ThreadSnapshot ofCurrentThread() {
            Thread thread = Thread.currentThread();
            String description = thread.toString();
            int at = description.lastIndexOf('@');
            String carrier = thread.isVirtual() && at >= 0 ? description.substring(at + 1) : null;
            return new ThreadSnapshot(thread.threadId(), thread.isVirtual(), carrier);
        }
    }

    public static ThreadsResponse of(String stack, ThreadSnapshot before, ThreadSnapshot after) {
        return new ThreadsResponse(stack, before.virtual() ? "virtual" : "platform", before, after,
                before.threadId() == after.threadId());
    }
}
