package dev.danilosantos.bookkeeper.auth;

import dev.danilosantos.bookkeeper.auth.exception.TooManyLoginAttemptsException;
import dev.danilosantos.bookkeeper.auth.service.LoginAttempts;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

class LoginAttemptsTest {

    private Instant now = Instant.parse("2026-12-30T12:00:00Z");

    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };

    private final LoginAttempts attempts = new LoginAttempts(3, Duration.ofMinutes(15), clock);

    private void register(String ip, int times) {
        for (int i = 0; i < times; i++) {
            attempts.register(ip);
        }
    }

    private TooManyLoginAttemptsException blocked(String ip) {
        return catchThrowableOfType(TooManyLoginAttemptsException.class, () -> attempts.register(ip));
    }

    @Test
    void blocksAnAddressAfterTheLimitAndSaysHowLongToWait() {
        register("203.0.113.7", 3);
        now = now.plus(Duration.ofMinutes(5));

        assertThat(blocked("203.0.113.7").getRetryAfter()).isEqualTo(Duration.ofMinutes(10));
        assertThatCode(() -> attempts.register("203.0.113.8")).doesNotThrowAnyException();
    }

    @Test
    void insistingWhileBlockedDoesNotExtendTheWait() {
        register("203.0.113.7", 3);
        now = now.plus(Duration.ofMinutes(14));
        blocked("203.0.113.7");
        now = now.plus(Duration.ofMinutes(1));

        assertThatCode(() -> attempts.register("203.0.113.7")).doesNotThrowAnyException();
    }

    @Test
    void aSuccessfulLoginStartsOver() {
        register("203.0.113.7", 2);
        attempts.clear("203.0.113.7");

        assertThatCode(() -> register("203.0.113.7", 3)).doesNotThrowAnyException();
    }

    @Test
    void addressesOfTheSameIpv6NetworkCountTogether() {
        attempts.register("2001:db8:1:2::1");
        attempts.register("2001:db8:1:2::2");
        attempts.register("2001:db8:1:2:ffff::3");

        assertThat(blocked("2001:db8:1:2::4")).isNotNull();
        assertThat(blocked("2001:db8:1:3::1")).isNull();
    }
}
