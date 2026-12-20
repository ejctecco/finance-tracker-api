package com.ejctecco.finance.category;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    Optional<Category> findByIdAndUserId(Long id, Long userId);

    List<Category> findAllByUserIdOrderByNameAscIdAsc(Long userId);

    List<Category> findAllByUserIdAndTypeOrderByNameAscIdAsc(Long userId, CategoryType type);

    @Query("""
            select count(c) > 0 from Category c
            where c.userId = :userId and c.type = :type and lower(c.name) = lower(:name)
              and (:excludeId is null or c.id <> :excludeId)""")
    boolean existsDuplicate(@Param("userId") Long userId, @Param("type") CategoryType type,
                            @Param("name") String name, @Param("excludeId") Long excludeId);
}
