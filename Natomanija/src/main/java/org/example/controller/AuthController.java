package org.example.controller;

import org.example.auth.JwtService;
import org.example.auth.LoginService;
import org.example.auth.RegistrationService;
import org.example.auth.UserResponse;
import org.example.library.IntrumentType;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final RegistrationService registrationService;
    private final LoginService loginService;
    private final JwtService jwtService;

    public AuthController(RegistrationService registrationService, LoginService loginService, JwtService jwtService) {
        this.registrationService = registrationService;
        this.loginService = loginService;
        this.jwtService = jwtService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public UserResponse register(@RequestBody RegistrationRequest request) {
        return registrationService.register(request.name(), request.email(), request.password(), request.instrument());
    }

    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@RequestBody LoginRequest request) {
        UserResponse user = loginService.authenticate(request.email(), request.password());
        Jwt token = jwtService.createToken(user.id());
        LoginResponse response = new LoginResponse(token.getTokenValue(), "Bearer", JwtService.TOKEN_LIFETIME.toSeconds());

        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.PRAGMA, "no-cache")
                .body(response);
    }

    public record LoginRequest(String email, String password) {
        @Override
        public String toString() {return "LoginRequest[email=" + email + ", password=[REDACTED]]";}
    }

    public record RegistrationRequest(String name, String email, String password, IntrumentType instrument) {
        @Override
        public String toString() {return "RegistrationRequest[name=" + name + ", email=" + email + ", password=[REDACTED], instrument=" + instrument + "]";}
    }

    public record LoginResponse(String accessToken, String tokenType, long expiresIn) {
        @Override
        public String toString() {return "LoginResponse[accessToken=[REDACTED], tokenType=" + tokenType + ", expiresIn=" + expiresIn + "]";}
    }
}
