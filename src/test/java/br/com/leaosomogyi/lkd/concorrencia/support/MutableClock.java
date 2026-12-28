package br.com.leaosomogyi.lkd.concorrencia.support;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

/** Relógio parado, que só anda quando o teste manda. No .NET: {@code FakeTimeProvider}. */
public final class MutableClock extends Clock {

    public static final Instant START = Instant.parse("2026-12-25T10:00:00.123Z");

    private volatile Instant now = START;

    public void advance(Duration duration) {
        now = now.plus(duration);
    }

    public void reset() {
        now = START;
    }

    @Override
    public Instant instant() {
        return now;
    }

    @Override
    public ZoneId getZone() {
        return ZoneOffset.UTC;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return this;
    }
}
