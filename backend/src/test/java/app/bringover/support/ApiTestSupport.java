package app.bringover.support;

import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.domain.user.UserRepository;
import app.bringover.security.JwtService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Base for API integration tests: H2 in MySQL mode, each test rolled back. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public abstract class ApiTestSupport {

    protected static final String PASSWORD = "Senha@12345";

    @Autowired protected MockMvc mvc;
    @Autowired protected UserRepository userRepository;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired protected JwtService jwtService;

    protected User newUser(String email, Role role, User manager) {
        User u = new User();
        u.setFullName(email.substring(0, email.indexOf('@')));
        u.setEmail(email);
        u.setPhoneE164("+5511988887777");
        u.setPasswordHash(passwordEncoder.encode(PASSWORD));
        u.setRole(role);
        u.setManager(manager);
        return userRepository.save(u);
    }

    protected String bearer(User user) {
        return "Bearer " + jwtService.generateAccessToken(user);
    }
}
