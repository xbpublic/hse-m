package com.olderadmin.repository;

import com.olderadmin.model.MenuConfig;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MenuConfigRepository extends JpaRepository<MenuConfig, Long> {
    Optional<MenuConfig> findByPath(String path);

    List<MenuConfig> findByVisibleOrderBySortNoAscIdAsc(Integer visible);
}
