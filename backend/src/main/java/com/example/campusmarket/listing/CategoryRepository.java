package com.example.campusmarket.listing;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, Short> {
    Optional<Category> findBySlug(String slug);

    List<Category> findAllByOrderById();
}
