package br.com.leaosomogyi.lkd.concorrencia.gateway;

/**
 * @param concurrent   impressões em curso logo depois de esta começar, contando com ela
 * @param waitedMillis quanto esperou pela vez
 */
public record PrintedLabel(int concurrent, long waitedMillis) {
}
