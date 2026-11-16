package com.saeed.backend.auth;

import com.saeed.backend.common.security.Role;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);
    boolean existsByFhirId(String fhirId);
    List<User> findAllByRoleIn(Collection<Role> roles);
}
