package dev.danilosantos.bookkeeper.user.repository;

import dev.danilosantos.bookkeeper.user.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Integer> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    Optional<User> findByIdAndActiveTrue(Integer id);

    List<User> findAllByActiveTrue();
}
