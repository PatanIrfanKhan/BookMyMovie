package com.example.BookMyMovie.Controller;

import com.example.BookMyMovie.Entity.User;
import com.example.BookMyMovie.Service.UserService;
import com.example.BookMyMovie.Utilities.JWTUtilities;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.Arrays;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/GoogleAuth")
@Slf4j
public class GoogleAuthController {
    private static final String STATE_SESSION_KEY = "BOOKMYMOVIE_GOOGLE_OAUTH_STATE";

    @Autowired private RestTemplate restTemplate;
    @Autowired private UserService userService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JWTUtilities jwtUtilities;

    @Value("${spring.security.auth2.client.registration.google.client-id}")
    private String clientId;
    @Value("${spring.security.auth2.client.registration.google.client-secret}")
    private String clientSecret;
    @Value("${google.oauth.redirect-uri}")
    private String redirectUri;
    @Value("${google.oauth.frontend-origin}")
    private String frontendOrigin;

    @GetMapping("/login")
    public void startLogin(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String state = UUID.randomUUID().toString();
        request.getSession(true).setAttribute(STATE_SESSION_KEY, state);
        String authorizationUrl = UriComponentsBuilder
                .fromUriString("https://accounts.google.com/o/oauth2/v2/auth")
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", redirectUri)
                .queryParam("response_type", "code")
                .queryParam("scope", "openid email profile")
                .queryParam("state", state)
                .queryParam("prompt", "select_account")
                .build().encode().toUriString();
        response.sendRedirect(authorizationUrl);
    }

    @GetMapping("/callback")
    public ResponseEntity<String> callback(@RequestParam String code,
                                           @RequestParam String state,
                                           HttpServletRequest request) {
        Object expectedState = request.getSession(false) == null ? null
                : request.getSession(false).getAttribute(STATE_SESSION_KEY);
        if (expectedState == null || !expectedState.equals(state)) return authResultPage(null);
        request.getSession(false).removeAttribute(STATE_SESSION_KEY);

        try {
            MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
            params.add("code", code);
            params.add("client_id", clientId);
            params.add("client_secret", clientSecret);
            params.add("redirect_uri", redirectUri);
            params.add("grant_type", "authorization_code");
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
            ResponseEntity<Map> tokenResponse = restTemplate.postForEntity(
                    "https://oauth2.googleapis.com/token",
                    new org.springframework.http.HttpEntity<>(params, headers), Map.class);

            String idToken = (String) tokenResponse.getBody().get("id_token");
            ResponseEntity<Map> userInfoResponse = restTemplate.getForEntity(
                    "https://oauth2.googleapis.com/tokeninfo?id_token=" + idToken, Map.class);
            if (!userInfoResponse.getStatusCode().is2xxSuccessful() || userInfoResponse.getBody() == null) {
                return authResultPage(null);
            }
            Map<String, Object> userInfo = userInfoResponse.getBody();
            String email = (String) userInfo.get("email");
            boolean verified = "true".equalsIgnoreCase(String.valueOf(userInfo.get("email_verified")));
            boolean correctAudience = clientId.equals(String.valueOf(userInfo.get("aud")));
            if (email == null || !verified || !correctAudience) return authResultPage(null);

            User user = userService.getUserByName(email);
            if (user == null) {
                User newUser = new User();
                newUser.setEmail(email);
                newUser.setUsername(email);
                newUser.setPassword(passwordEncoder.encode(UUID.randomUUID().toString()));
                newUser.setRoles(Arrays.asList("USER"));
                user = userService.saveUser(newUser);
            }
            return authResultPage(jwtUtilities.createToken(user.getUsername()));
        } catch (Exception e) {
            log.warn("Google login failed: {}", e.getMessage());
            return authResultPage(null);
        }
    }

    private ResponseEntity<String> authResultPage(String token) {
        String message = token == null
                ? "{\"type\":\"BOOKMYMOVIE_GOOGLE_AUTH_ERROR\",\"message\":\"Google sign-in could not be completed. Please try again.\"}"
                : "{\"type\":\"BOOKMYMOVIE_GOOGLE_AUTH_SUCCESS\",\"token\":\"" + token + "\"}";
        String safeOrigin = frontendOrigin.replace("\\", "\\\\").replace("\"", "\\\"");
        String html = "<!doctype html><html><head><meta charset=\"utf-8\"></head><body>"
                + "<p>Returning to BookMyMovie…</p><script>"
                + "if(window.opener){window.opener.postMessage(" + message + ",\"" + safeOrigin + "\");window.close();}"
                + "else{document.body.textContent='Sign-in finished. You can close this window.';}"
                + "</script></body></html>";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.TEXT_HTML);
        return new ResponseEntity<>(html, headers, HttpStatus.OK);
    }
}
