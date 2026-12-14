package com.saeed.message.message.user;

import com.saeed.message.common.security.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface MessageUserRepository extends JpaRepository<MessageUser, UUID> {
    List<MessageUser> findAllByRoleIn(Collection<Role> roles);
}
