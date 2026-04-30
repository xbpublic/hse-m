package com.olderadmin.repository;

import com.olderadmin.model.UserAuthBinding;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserAuthBindingRepository extends JpaRepository<UserAuthBinding, Long> {
    Optional<UserAuthBinding> findByAuthTypeAndAuthSubjectAndBindingStatus(String authType, String authSubject, String bindingStatus);

    List<UserAuthBinding> findByUserIdAndBindingStatus(Long userId, String bindingStatus);

    Optional<UserAuthBinding> findByAuthTypeAndAuthSubject(String authType, String authSubject);

    boolean existsByUserIdAndAuthTypeAndBindingStatus(Long userId, String authType, String bindingStatus);
}
