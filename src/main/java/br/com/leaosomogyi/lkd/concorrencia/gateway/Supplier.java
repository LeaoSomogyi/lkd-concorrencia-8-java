package br.com.leaosomogyi.lkd.concorrencia.gateway;

import java.math.BigDecimal;

/** Os três fornecedores de mentira: quanto demoram e que fração do preço de catálogo cobram. A ordem é a da resposta. */
public enum Supplier {

    ALFA("alfa", 100, 100, "1.00"),
    BETA("beta", 150, 3000, "0.97"),
    GAMA("gama", 200, 200, "0.93");

    private final String id;
    private final long latencyMillis;
    private final long slowLatencyMillis;
    private final BigDecimal factor;

    Supplier(String id, long latencyMillis, long slowLatencyMillis, String factor) {
        this.id = id;
        this.latencyMillis = latencyMillis;
        this.slowLatencyMillis = slowLatencyMillis;
        this.factor = new BigDecimal(factor);
    }

    /** O nome no JSON. */
    public String id() {
        return id;
    }

    long latencyMillis(boolean slow) {
        return slow ? slowLatencyMillis : latencyMillis;
    }

    BigDecimal factor() {
        return factor;
    }
}
