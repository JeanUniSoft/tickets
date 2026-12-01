package pe.edu.utp.tickets.service;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import pe.edu.utp.tickets.dto.LoginRequest;
import pe.edu.utp.tickets.dto.TokenResponse;
import pe.edu.utp.tickets.model.Role;
import pe.edu.utp.tickets.model.User;
import pe.edu.utp.tickets.repository.UserRepository;
import pe.edu.utp.tickets.security.JwtService;

@Service
@Transactional(readOnly = true)
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final UserRepository userRepository;

    public AuthService(AuthenticationManager authenticationManager, JwtService jwtService,
            UserRepository userRepository) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    // Lanza BadCredentialsException si el usuario no existe o la contraseña no coincide
    public TokenResponse login(LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(request.username(), request.password()));
        User user = userRepository.findWithRolesByUsername(authentication.getName()).orElseThrow();
        return new TokenResponse(
                jwtService.generateToken(user.getUsername()),
                user.getUsername(),
                user.getFullName(),
                user.getRoles().stream().map(Role::getName).sorted().toList());
    }
}
