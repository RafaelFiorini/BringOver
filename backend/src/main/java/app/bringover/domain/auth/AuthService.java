package app.bringover.domain.auth;

import app.bringover.common.exception.ResourceNotFoundException;
import app.bringover.domain.auth.dto.AuthConfigResponse;
import app.bringover.domain.auth.dto.AuthResponse;
import app.bringover.domain.auth.dto.GoogleLoginRequest;
import app.bringover.domain.auth.dto.LoginRequest;
import app.bringover.domain.auth.dto.RefreshTokenRequest;
import app.bringover.domain.permission.PermissionService;
import app.bringover.domain.user.User;
import app.bringover.domain.user.UserRepository;
import app.bringover.domain.user.dto.UserResponse;
import app.bringover.security.JwtService;
import app.bringover.security.UserPrincipal;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final PermissionService permissionService;
    private final GoogleTokenVerifier googleTokenVerifier;
    private final String googleClientId;

    public AuthService(
            AuthenticationManager authenticationManager,
            UserRepository userRepository,
            JwtService jwtService,
            PermissionService permissionService,
            GoogleTokenVerifier googleTokenVerifier,
            @Value("${app.auth.google.client-id:}") String googleClientId
    ) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.permissionService = permissionService;
        this.googleTokenVerifier = googleTokenVerifier;
        this.googleClientId = googleClientId == null ? "" : googleClientId.trim();
    }

    public AuthConfigResponse getAuthConfig() {
        boolean enabled = !googleClientId.isBlank();
        return new AuthConfigResponse(enabled, enabled ? googleClientId : null);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
        );

        User user = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));

        return buildAuthResponse(user);
    }

    @Transactional
    public AuthResponse loginWithGoogle(GoogleLoginRequest request) {
        if (googleClientId.isBlank()) {
            throw new BadCredentialsException("Login com Google não está configurado neste ambiente.");
        }

        GoogleTokenVerifier.GoogleIdentity identity = googleTokenVerifier.verify(request.idToken())
                .orElseThrow(() -> new BadCredentialsException("Token do Google inválido ou expirado."));

        if (!identity.emailVerified()) {
            throw new BadCredentialsException("O e-mail da conta Google não está verificado.");
        }

        User user = userRepository.findByEmailIgnoreCase(identity.email())
                .orElseThrow(() -> new BadCredentialsException(
                        "E-mail " + identity.email() + " não está cadastrado no BringOver CRM. Solicite acesso ao administrador."
                ));

        if (!user.isActive()) {
            throw new DisabledException("Conta de usuário inativa.");
        }

        if (user.getOauthSubjectId() != null
                && "GOOGLE".equalsIgnoreCase(user.getOauthProvider())
                && !Objects.equals(user.getOauthSubjectId(), identity.subject())) {
            throw new BadCredentialsException("Esta conta já está vinculada a outro perfil Google.");
        }

        boolean changed = false;
        if (user.getOauthSubjectId() == null) {
            user.setOauthProvider("GOOGLE");
            user.setOauthSubjectId(identity.subject());
            changed = true;
        }
        if (user.isMustChangePassword()) {
            user.setMustChangePassword(false);
            changed = true;
        }
        if (changed) {
            user = userRepository.save(user);
        }

        return buildAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public AuthResponse refresh(RefreshTokenRequest request) {
        Claims claims;
        try {
            claims = jwtService.parseAndValidate(request.refreshToken());
        } catch (JwtException | IllegalArgumentException ex) {
            throw new BadCredentialsException("Invalid or expired refresh token.");
        }

        if (!jwtService.isTokenOfType(claims, JwtService.TYPE_REFRESH)) {
            throw new BadCredentialsException("Provided token is not a refresh token.");
        }

        User user = userRepository.findByEmailIgnoreCase(claims.getSubject())
                .orElseThrow(() -> new BadCredentialsException("User not found for token."));

        if (!user.isActive()) {
            throw new DisabledException("User account is inactive.");
        }

        return buildAuthResponse(user);
    }

    @Transactional(readOnly = true)
    public UserResponse getCurrentUser(UserPrincipal principal) {
        User user = userRepository.findById(principal.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Authenticated user not found."));
        return UserResponse.from(user);
    }

    private AuthResponse buildAuthResponse(User user) {
        String accessToken = jwtService.generateAccessToken(user);
        String refreshToken = jwtService.generateRefreshToken(user);
        var permissions = permissionService.getPermissionsForRole(user.getRole());
        return AuthResponse.of(accessToken, refreshToken, jwtService.getAccessExpirationMs(), UserResponse.from(user), permissions);
    }
}
