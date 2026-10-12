package dev.danilosantos.bookkeeper.user;

import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void persistsAndFindsUserByEmail() {
        User user = new User();
        user.setName("Danilo Santos");
        user.setEmail("danilo@example.com");
        user.setPassword("hashed-password");

        userRepository.save(user);

        Optional<User> found = userRepository.findByEmail("danilo@example.com");

        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("Danilo Santos");
        assertThat(found.get().getId()).isNotNull();
    }

    @Test
    void allowsNullPasswordForExternallyAuthenticatedUsers() {
        User user = new User();
        user.setName("Google User");
        user.setEmail("google.user@example.com");
        user.setPassword(null);

        User saved = userRepository.save(user);

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getPassword()).isNull();
    }

    @Test
    void existsByEmailReturnsTrueWhenEmailIsTaken() {
        User user = new User();
        user.setName("Existing User");
        user.setEmail("existing@example.com");
        user.setPassword("hashed-password");
        userRepository.save(user);

        assertThat(userRepository.existsByEmail("existing@example.com")).isTrue();
        assertThat(userRepository.existsByEmail("missing@example.com")).isFalse();
    }

    @Test
    void newUsersAreActiveByDefault() {
        User user = new User();
        user.setName("Active User");
        user.setEmail("active@example.com");
        user.setPassword("hashed-password");

        User saved = userRepository.save(user);

        assertThat(saved.isActive()).isTrue();
    }

    @Test
    void softDeletedUserRowStillExistsButIsExcludedFromActiveQueries() {
        User user = new User();
        user.setName("Soft Deleted User");
        user.setEmail("soft-deleted@example.com");
        user.setPassword("hashed-password");
        User saved = userRepository.save(user);
        Integer id = saved.getId();

        saved.setActive(false);
        userRepository.save(saved);

        assertThat(userRepository.findById(id)).isPresent();
        assertThat(userRepository.findByIdAndActiveTrue(id)).isEmpty();
        assertThat(userRepository.findAllByActiveTrue())
                .extracting(User::getId)
                .doesNotContain(id);
    }
}
