package com.eventplatform.iam;

import com.eventplatform.shared.ApiResponse;
import com.eventplatform.shared.CurrentUserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final IamService iamService;
    private final CurrentUserService currentUserService;

    public AuthController(IamService iamService, CurrentUserService currentUserService) {
        this.iamService = iamService;
        this.currentUserService = currentUserService;
    }

    public record RegisterRequest(
            @NotBlank @Email String email,
            @Size(max = 20) String phone,
            @NotBlank @Size(min = 2, max = 140) String fullName,
            @NotBlank @Size(min = 8, max = 128) String password,
            String accountType,
            String preferredLocale
    ) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}

    public record UpdateProfileRequest(
            @Size(min = 2, max = 140) String fullName,
            @Size(max = 20) String phone,
            @Size(max = 16) String preferredLocale
    ) {}

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<IamService.AuthTokensDto>> register(
            @Valid @RequestBody RegisterRequest req, HttpServletRequest http) {
        var result = iamService.register(
                new IamService.RegisterCommand(
                        req.email(), req.phone(), req.fullName(), req.password(), req.accountType(), req.preferredLocale()),
                http.getHeader("User-Agent"),
                http.getRemoteAddr());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(result, "Account created successfully."));
    }

    @PostMapping("/login")
    public ApiResponse<IamService.AuthTokensDto> login(
            @Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        var result = iamService.login(
                new IamService.LoginCommand(req.email(), req.password()),
                http.getHeader("User-Agent"),
                http.getRemoteAddr());
        return ApiResponse.ok(result);
    }

    @PostMapping("/refresh")
    public ApiResponse<IamService.AuthTokensDto> refresh(
            @Valid @RequestBody RefreshRequest req, HttpServletRequest http) {
        return ApiResponse.ok(iamService.refresh(
                req.refreshToken(), http.getHeader("User-Agent"), http.getRemoteAddr()));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestBody(required = false) RefreshRequest req) {
        if (req != null) {
            iamService.logout(req.refreshToken());
        }
        return ApiResponse.ok(null, "Signed out.");
    }

    @GetMapping("/me")
    public ApiResponse<IamService.UserProfileDto> me() {
        return ApiResponse.ok(iamService.getProfile(currentUserService.requireUserId()));
    }

    @PatchMapping("/me")
    public ApiResponse<IamService.UserProfileDto> updateMe(@Valid @RequestBody UpdateProfileRequest req) {
        return ApiResponse.ok(iamService.updateProfile(
                currentUserService.requireUserId(), req.fullName(), req.phone(), req.preferredLocale()));
    }
}
