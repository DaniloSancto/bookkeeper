package dev.danilosantos.bookkeeper.category.repository;

import dev.danilosantos.bookkeeper.category.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    Optional<Category> findByIdAndUserIdAndActiveTrue(Long id, Integer userId);

    boolean existsByIdAndUserIdAndActiveTrue(Long id, Integer userId);

    List<Category> findAllByUserIdAndActiveTrueOrderByNameAsc(Integer userId);

    boolean existsByUserIdAndNameAndActiveTrue(Integer userId, String name);
}
