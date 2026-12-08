package app.bringover.domain.auth;

import app.bringover.common.exception.ResourceNotFoundException;
import app.bringover.domain.auth.dto.AuthResponse;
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

    public AuthService(
            AuthenticationManager authenticationManager,
            UserRepository userRepository,
            JwtService jwtService,
            PermissionService permissionService
    ) {
        this.authenticationManager = authenticationManager;
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.permissionService = permissionService;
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
