package dev.danilosantos.bookkeeper.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.time.Instant;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtConfigTest {

    private final JwtConfig config = new JwtConfig();

    @TempDir
    private Path dir;

    private KeyPair load(String location) {
        return config.rsaKeyPair(location, new DefaultResourceLoader());
    }

    private String pemFile(String name) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        String body = Base64.getMimeEncoder(64, "\n".getBytes())
                .encodeToString(generator.generateKeyPair().getPrivate().getEncoded());
        Path file = dir.resolve(name);
        Files.writeString(file, "-----BEGIN PRIVATE KEY-----\n" + body + "\n-----END PRIVATE KEY-----\n");
        return file.toUri().toString();
    }

    private String issueToken(KeyPair keys) {
        Instant now = Instant.now();
        return config.jwtEncoder(keys).encode(JwtEncoderParameters.from(JwtClaimsSet.builder()
                .subject("someone@example.com").issuedAt(now).expiresAt(now.plusSeconds(60)).build())).getTokenValue();
    }

    @Test
    void tokenIssuedBeforeARestartIsStillValidWithTheSameKeyFile() throws Exception {
        String location = pemFile("jwt.pem");

        String token = issueToken(load(location));

        assertThat(config.jwtDecoder(load(location)).decode(token).getSubject()).isEqualTo("someone@example.com");
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() throws Exception {
        String token = issueToken(load(pemFile("other.pem")));

        assertThatThrownBy(() -> config.jwtDecoder(load(pemFile("jwt.pem"))).decode(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void generatesAKeyOnlyWhenNoneIsConfigured() {
        assertThat(load(null).getPrivate()).isNotNull();

        // Configured but empty is a mistake: a generated key would hide it until the next restart.
        assertThatThrownBy(() -> load(" ")).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("bookkeeper.auth.private-key-location");
    }

    @Test
    void refusesToStartWithAMissingOrInvalidKeyFile() throws IOException {
        Path garbage = Files.writeString(dir.resolve("garbage.pem"), "not a key");

        assertThatThrownBy(() -> load(dir.resolve("missing.pem").toUri().toString()))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> load(garbage.toUri().toString())).isInstanceOf(IllegalStateException.class);
    }
}
