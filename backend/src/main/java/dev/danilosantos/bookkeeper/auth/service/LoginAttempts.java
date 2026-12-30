package dev.danilosantos.bookkeeper.auth.service;

import dev.danilosantos.bookkeeper.auth.exception.TooManyLoginAttemptsException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Slows down password guessing: a client address gets a few attempts per window. Counted per address
 * and not per account, or anyone who knows the user's email could lock them out. Kept in memory, which
 * is enough for a single instance; a restart forgets it.
 */
@Component
public class LoginAttempts {

    private record Window(int count, Instant endsAt) {
    }

    private final int maxAttempts;
    private final Duration window;
    private final Clock clock;
    private final Map<String, Window> windows = new HashMap<>();

    @Autowired
    public LoginAttempts(@Value("${bookkeeper.auth.login-max-attempts}") int maxAttempts,
                         @Value("${bookkeeper.auth.login-attempts-window}") Duration window) {
        this(maxAttempts, window, Clock.systemUTC());
    }

    public LoginAttempts(int maxAttempts, Duration window, Clock clock) {
        this.maxAttempts = maxAttempts;
        this.window = window;
        this.clock = clock;
    }

    /** Counts before the password is checked, so simultaneous guesses can't slip past the limit. */
    public synchronized void register(String address) {
        Instant now = clock.instant();
        windows.values().removeIf(w -> !w.endsAt().isAfter(now));

        Window current = windows.getOrDefault(key(address), new Window(0, now.plus(window)));
        if (current.count() >= maxAttempts) {
            throw new TooManyLoginAttemptsException(Duration.between(now, current.endsAt()));
        }
        windows.put(key(address), new Window(current.count() + 1, current.endsAt()));
    }

    /** After a successful login. */
    public synchronized void clear(String address) {
        windows.remove(key(address));
    }

    /** One IPv6 customer owns a whole /64 network, so its addresses count as one. */
    private static String key(String address) {
        try {
            if (InetAddress.ofLiteral(address) instanceof Inet6Address ipv6) {
                return Arrays.toString(Arrays.copyOf(ipv6.getAddress(), 8));
            }
        } catch (IllegalArgumentException ex) {
            // Not an IP literal: use it as it is.
        }
        return address;
    }
}
