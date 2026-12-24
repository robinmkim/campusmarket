package com.example.campusmarket.auth;

import com.example.campusmarket.auth.AuthDtos.AuthResponse;
import com.example.campusmarket.auth.AuthDtos.LoginRequest;
import com.example.campusmarket.auth.AuthDtos.MeResponse;
import com.example.campusmarket.auth.AuthDtos.SignupRequest;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
class AuthController {
    private final AuthService auth;

    AuthController(AuthService auth) {
        this.auth = auth;
    }

    @PostMapping("/auth/signup")
    @ResponseStatus(HttpStatus.CREATED)
    @SecurityRequirements
    AuthResponse signup(@Valid @RequestBody SignupRequest body) {
        return auth.signup(body);
    }

    @PostMapping("/auth/login")
    @SecurityRequirements
    AuthResponse login(@Valid @RequestBody LoginRequest body) {
        return auth.login(body);
    }

    @GetMapping("/me")
    MeResponse me(CurrentUser me) {
        return auth.me(me);
    }
}
