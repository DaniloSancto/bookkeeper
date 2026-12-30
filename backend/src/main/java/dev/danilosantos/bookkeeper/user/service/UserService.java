package dev.danilosantos.bookkeeper.user.service;

import dev.danilosantos.bookkeeper.user.dto.CreateUserRequest;
import dev.danilosantos.bookkeeper.user.dto.UpdateUserRequest;
import dev.danilosantos.bookkeeper.user.dto.UserResponse;
import dev.danilosantos.bookkeeper.user.entity.User;
import dev.danilosantos.bookkeeper.user.exception.EmailAlreadyInUseException;
import dev.danilosantos.bookkeeper.user.exception.RegistrationClosedException;
import dev.danilosantos.bookkeeper.user.exception.UserNotFoundException;
import dev.danilosantos.bookkeeper.user.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean registrationEnabled;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       @Value("${bookkeeper.auth.registration-enabled}") boolean registrationEnabled) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.registrationEnabled = registrationEnabled;
    }

    @Transactional
    public UserResponse create(CreateUserRequest request) {
        if (!registrationEnabled) {
            throw new RegistrationClosedException();
        }
        if (userRepository.existsByEmail(request.email())) {
            throw new EmailAlreadyInUseException(request.email());
        }

        User user = new User();
        user.setName(request.name());
        user.setEmail(request.email());
        user.setPassword(passwordEncoder.encode(request.password()));

        return UserResponse.from(userRepository.save(user));
    }

    @Transactional(readOnly = true)
    public UserResponse findSelf(String email) {
        return UserResponse.from(findActiveUserOrThrow(email));
    }

    @Transactional
    public UserResponse updateSelf(String email, UpdateUserRequest request) {
        User user = findActiveUserOrThrow(email);

        if (!user.getEmail().equals(request.email()) && userRepository.existsByEmail(request.email())) {
            throw new EmailAlreadyInUseException(request.email());
        }

        user.setName(request.name());
        user.setEmail(request.email());
        if (request.password() != null && !request.password().isBlank()) {
            user.setPassword(passwordEncoder.encode(request.password()));
        }

        return UserResponse.from(userRepository.save(user));
    }

    @Transactional
    public void deleteSelf(String email) {
        User user = findActiveUserOrThrow(email);
        user.setActive(false);
        userRepository.save(user);
    }

    private User findActiveUserOrThrow(String email) {
        return userRepository.findByEmail(email)
                .filter(User::isActive)
                .orElseThrow(() -> new UserNotFoundException(email));
    }
}
