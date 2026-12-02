package com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.port;

import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.domain.User;

import java.util.List;
import java.util.Optional;

public interface UserRepositoryPort {

    User save(User user);
    Optional<User> findById(Long id);
    void deleteById(Long id);
    Optional<User> findByEmail(String email);

    /** E-mails antigos podem ter maiúsculas: a unicidade compara sem diferenciar. */
    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmail(String email);

    List<User> findAll();
}