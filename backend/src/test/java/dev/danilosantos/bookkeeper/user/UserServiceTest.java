package dev.danilosantos.bookkeeper.user;

import dev.danilosantos.bookkeeper.user.dto.CreateUserRequest;
import dev.danilosantos.bookkeeper.user.dto.UpdateUserRequest;
import dev.danilosantos.bookkeeper.user.dto.UserResponse;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.exception.EmailAlreadyInUseException;
import dev.danilosantos.bookkeeper.user.exception.UserNotFoundException;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import dev.danilosantos.bookkeeper.user.service.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UserService userService;

    private UserService service() {
        return new UserService(userRepository, passwordEncoder, true);
    }

    @Test
    void createsUserWithHashedPassword() {
        userService = service();
        CreateUserRequest request = new CreateUserRequest("Danilo Santos", "danilo@example.com", "plain-password");

        when(userRepository.existsByEmail("danilo@example.com")).thenReturn(false);
        when(passwordEncoder.encode("plain-password")).thenReturn("hashed-password");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> {
            User user = invocation.getArgument(0);
            user.setId(1);
            return user;
        });

        UserResponse response = userService.create(request);

        assertThat(response.id()).isEqualTo(1);
        assertThat(response.name()).isEqualTo("Danilo Santos");
        assertThat(response.email()).isEqualTo("danilo@example.com");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getPassword()).isEqualTo("hashed-password");
    }

    @Test
    void rejectsCreateWhenEmailAlreadyInUse() {
        userService = service();
        CreateUserRequest request = new CreateUserRequest("Danilo Santos", "danilo@example.com", "plain-password");
        when(userRepository.existsByEmail("danilo@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.create(request))
                .isInstanceOf(EmailAlreadyInUseException.class);

        verify(userRepository, never()).save(any());
    }

    @Test
    void findsOwnProfileByEmail() {
        userService = service();
        User user = new User();
        user.setId(1);
        user.setName("Danilo Santos");
        user.setEmail("danilo@example.com");
        when(userRepository.findByEmail("danilo@example.com")).thenReturn(Optional.of(user));

        UserResponse response = userService.findSelf("danilo@example.com");

        assertThat(response.id()).isEqualTo(1);
        assertThat(response.email()).isEqualTo("danilo@example.com");
    }

    @Test
    void throwsWhenOwnProfileIsInactiveOrMissing() {
        userService = service();
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.findSelf("missing@example.com"))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void updatesOwnNameAndEmailWithoutTouchingPasswordWhenNotProvided() {
        userService = service();
        User existing = new User();
        existing.setId(1);
        existing.setName("Old Name");
        existing.setEmail("old@example.com");
        existing.setPassword("already-hashed");

        when(userRepository.findByEmail("old@example.com")).thenReturn(Optional.of(existing));
        when(userRepository.existsByEmail("new@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateUserRequest request = new UpdateUserRequest("New Name", "new@example.com", null);
        UserResponse response = userService.updateSelf("old@example.com", request);

        assertThat(response.name()).isEqualTo("New Name");
        assertThat(response.email()).isEqualTo("new@example.com");
        assertThat(existing.getPassword()).isEqualTo("already-hashed");
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    void updatesOwnPasswordWhenProvided() {
        userService = service();
        User existing = new User();
        existing.setId(1);
        existing.setName("Danilo Santos");
        existing.setEmail("danilo@example.com");
        existing.setPassword("old-hash");

        when(userRepository.findByEmail("danilo@example.com")).thenReturn(Optional.of(existing));
        when(passwordEncoder.encode("new-password")).thenReturn("new-hash");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateUserRequest request = new UpdateUserRequest("Danilo Santos", "danilo@example.com", "new-password");
        userService.updateSelf("danilo@example.com", request);

        assertThat(existing.getPassword()).isEqualTo("new-hash");
    }

    @Test
    void rejectsUpdateWhenNewEmailBelongsToAnotherUser() {
        userService = service();
        User existing = new User();
        existing.setId(1);
        existing.setName("Danilo Santos");
        existing.setEmail("danilo@example.com");

        when(userRepository.findByEmail("danilo@example.com")).thenReturn(Optional.of(existing));
        when(userRepository.existsByEmail("taken@example.com")).thenReturn(true);

        UpdateUserRequest request = new UpdateUserRequest("Danilo Santos", "taken@example.com", null);

        assertThatThrownBy(() -> userService.updateSelf("danilo@example.com", request))
                .isInstanceOf(EmailAlreadyInUseException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void throwsWhenUpdatingNonExistentSelf() {
        userService = service();
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        UpdateUserRequest request = new UpdateUserRequest("Name", "email@example.com", null);

        assertThatThrownBy(() -> userService.updateSelf("missing@example.com", request))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void softDeletesOwnAccountByFlaggingItInactive() {
        userService = service();
        User existing = new User();
        existing.setId(1);
        existing.setName("Danilo Santos");
        existing.setEmail("danilo@example.com");
        when(userRepository.findByEmail("danilo@example.com")).thenReturn(Optional.of(existing));

        userService.deleteSelf("danilo@example.com");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().isActive()).isFalse();
    }

    @Test
    void throwsWhenDeletingNonExistentSelf() {
        userService = service();
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.deleteSelf("missing@example.com"))
                .isInstanceOf(UserNotFoundException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void treatsInactiveAccountAsNotFoundForSelfOperations() {
        userService = service();
        User inactive = new User();
        inactive.setId(1);
        inactive.setEmail("danilo@example.com");
        inactive.setActive(false);
        when(userRepository.findByEmail("danilo@example.com")).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> userService.findSelf("danilo@example.com"))
                .isInstanceOf(UserNotFoundException.class);
    }
}
