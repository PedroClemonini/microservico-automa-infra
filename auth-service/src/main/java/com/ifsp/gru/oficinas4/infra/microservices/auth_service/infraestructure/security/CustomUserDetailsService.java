package com.ifsp.gru.oficinas4.infra.microservices.auth_service.infraestructure.security;


import com.ifsp.gru.oficinas4.infra.microservices.auth_service.core.port.UserRepositoryPort;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private final UserRepositoryPort userRepositoryPort;

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {


        // Exato primeiro (sub do JWT); no login, o e-mail digitado pode vir com maiúsculas ou espaços
        return userRepositoryPort.findByEmail(email)
                .or(() -> email == null ? java.util.Optional.empty() : userRepositoryPort.findByEmailIgnoreCase(email.trim()))
                .orElseThrow(() -> new UsernameNotFoundException("Usuário não encontrado com email: " + email));
    }
}