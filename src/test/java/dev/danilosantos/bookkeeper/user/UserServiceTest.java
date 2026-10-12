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

import java.util.List;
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
        return new UserService(userRepository, passwordEncoder);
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
    void findsAllActiveUsers() {
        userService = service();
        User user = new User();
        user.setId(1);
        user.setName("Danilo Santos");
        user.setEmail("danilo@example.com");
        when(userRepository.findAllByActiveTrue()).thenReturn(List.of(user));

        List<UserResponse> result = userService.findAll();

        assertThat(result).hasSize(1);
        assertThat(result.get(0).email()).isEqualTo("danilo@example.com");
    }

    @Test
    void findsActiveUserById() {
        userService = service();
        User user = new User();
        user.setId(1);
        user.setName("Danilo Santos");
        user.setEmail("danilo@example.com");
        when(userRepository.findByIdAndActiveTrue(1)).thenReturn(Optional.of(user));

        UserResponse response = userService.findById(1);

        assertThat(response.id()).isEqualTo(1);
    }

    @Test
    void throwsWhenUserNotFoundById() {
        userService = service();
        when(userRepository.findByIdAndActiveTrue(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.findById(99))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void updatesNameAndEmailWithoutTouchingPasswordWhenNotProvided() {
        userService = service();
        User existing = new User();
        existing.setId(1);
        existing.setName("Old Name");
        existing.setEmail("old@example.com");
        existing.setPassword("already-hashed");

        when(userRepository.findByIdAndActiveTrue(1)).thenReturn(Optional.of(existing));
        when(userRepository.existsByEmail("new@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateUserRequest request = new UpdateUserRequest("New Name", "new@example.com", null);
        UserResponse response = userService.update(1, request);

        assertThat(response.name()).isEqualTo("New Name");
        assertThat(response.email()).isEqualTo("new@example.com");
        assertThat(existing.getPassword()).isEqualTo("already-hashed");
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    void updatesPasswordWhenProvided() {
        userService = service();
        User existing = new User();
        existing.setId(1);
        existing.setName("Danilo Santos");
        existing.setEmail("danilo@example.com");
        existing.setPassword("old-hash");

        when(userRepository.findByIdAndActiveTrue(1)).thenReturn(Optional.of(existing));
        when(passwordEncoder.encode("new-password")).thenReturn("new-hash");
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UpdateUserRequest request = new UpdateUserRequest("Danilo Santos", "danilo@example.com", "new-password");
        userService.update(1, request);

        assertThat(existing.getPassword()).isEqualTo("new-hash");
    }

    @Test
    void rejectsUpdateWhenNewEmailBelongsToAnotherUser() {
        userService = service();
        User existing = new User();
        existing.setId(1);
        existing.setName("Danilo Santos");
        existing.setEmail("danilo@example.com");

        when(userRepository.findByIdAndActiveTrue(1)).thenReturn(Optional.of(existing));
        when(userRepository.existsByEmail("taken@example.com")).thenReturn(true);

        UpdateUserRequest request = new UpdateUserRequest("Danilo Santos", "taken@example.com", null);

        assertThatThrownBy(() -> userService.update(1, request))
                .isInstanceOf(EmailAlreadyInUseException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void throwsWhenUpdatingNonExistentUser() {
        userService = service();
        when(userRepository.findByIdAndActiveTrue(99)).thenReturn(Optional.empty());

        UpdateUserRequest request = new UpdateUserRequest("Name", "email@example.com", null);

        assertThatThrownBy(() -> userService.update(99, request))
                .isInstanceOf(UserNotFoundException.class);
    }

    @Test
    void softDeletesExistingUserByFlaggingItInactive() {
        userService = service();
        User existing = new User();
        existing.setId(1);
        existing.setName("Danilo Santos");
        existing.setEmail("danilo@example.com");
        when(userRepository.findByIdAndActiveTrue(1)).thenReturn(Optional.of(existing));

        userService.delete(1);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().isActive()).isFalse();
        verify(userRepository, never()).deleteById(any());
    }

    @Test
    void throwsWhenDeletingNonExistentUser() {
        userService = service();
        when(userRepository.findByIdAndActiveTrue(99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.delete(99))
                .isInstanceOf(UserNotFoundException.class);
        verify(userRepository, never()).save(any());
    }
}
