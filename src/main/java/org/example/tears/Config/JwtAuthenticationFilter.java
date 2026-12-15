package org.example.tears.Config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.example.tears.Enums.UserStatus;
import org.example.tears.Model.JwtUtil;
import org.example.tears.Model.User;
import org.example.tears.Repository.UserRepository;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;

import java.io.IOException;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ACCOUNT_DISABLED = "ACCOUNT_DISABLED";

    private final JwtUtil jwtUtil;
    private final UserRepository userRepository;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String header = request.getHeader("Authorization");

        // No token
        if (header == null || !header.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.substring(7);

        try {

            // =========================
            // TOKEN TYPE
            // =========================

            String tokenType = jwtUtil.getTokenType(token);

            if (!"ACCESS".equals(tokenType)) {

                SecurityContextHolder.clearContext();

                sendAuthError(
                        request,
                        response,
                        "ACCESS_TOKEN_INVALID"
                );

                return;
            }

            // =========================
            // PHONE
            // =========================

            String phone = jwtUtil.getPhoneFromToken(token);

            // =========================
            // ROLE
            // =========================

            String role = jwtUtil.getRoleFromToken(token);

            if (phone == null || role == null) {

                SecurityContextHolder.clearContext();

                sendAuthError(
                        request,
                        response,
                        "ACCESS_TOKEN_INVALID"
                );

                return;
            }

            // =========================
            // USER
            // =========================

            User user = userRepository
                    .findByPhoneNumber(phone)
                    .orElse(null);

            if (user == null) {

                SecurityContextHolder.clearContext();

                sendAuthError(
                        request,
                        response,
                        "USER_NOT_FOUND"
                );

                return;
            }

            // =========================
            // DISABLED ACCOUNT
            // =========================
            // التعطيل يسري فورًا ولو كان التوكن ما زال صالحًا

            if (user.getStatus() == UserStatus.INACTIVE) {

                SecurityContextHolder.clearContext();

                sendAuthError(
                        request,
                        response,
                        ACCOUNT_DISABLED
                );

                return;
            }

            // =========================
            // AUTHENTICATION
            // =========================
            // الدور الحالي من قاعدة البيانات (لا من التوكن): تغيير الدور يسري فورًا

            String effectiveRole = effectiveRole(user, role);

            UsernamePasswordAuthenticationToken auth =
                    new UsernamePasswordAuthenticationToken(
                            user,
                            null,
                            List.of(
                                    new SimpleGrantedAuthority(
                                            "ROLE_" + effectiveRole
                                    )
                            )
                    );

            SecurityContextHolder
                    .getContext()
                    .setAuthentication(auth);

            filterChain.doFilter(request, response);

        }

        // =========================
        // EXPIRED
        // =========================

        catch (ExpiredJwtException e) {

            SecurityContextHolder.clearContext();

            sendAuthError(
                        request,
                        response,
                    "ACCESS_TOKEN_EXPIRED"
            );
        }

        // =========================
        // INVALID
        // =========================

        catch (JwtException | IllegalArgumentException e) {

            SecurityContextHolder.clearContext();

            sendAuthError(
                        request,
                        response,
                    "ACCESS_TOKEN_INVALID"
            );
        }
    }

    private void sendAuthError(
            HttpServletRequest request,
            HttpServletResponse response,
            String error
    ) throws IOException {
        // نفس الحقل "error" السابق + الرسالة الموحدة بلغة الطلب
        org.example.tears.Api.ApiErrorWriter.write(
                request, response, HttpServletResponse.SC_UNAUTHORIZED, error);
    }

    /** الدور الفعلي: دور المستخدم المحفوظ، وعند غيابه دور التوكن (سلوك سابق). */
    static String effectiveRole(User user, String tokenRole) {
        return user.getRole() != null ? user.getRole().name() : tokenRole;
    }

    /** مسارات تحت /auth/ تتطلب توكنًا، فيمر بها الفلتر (بقية /auth/ عامة كما كانت). */
    static final List<String> AUTHENTICATED_AUTH_PATHS = List.of(
            "/api/v1/tears/auth/dev/delete/",
            "/api/v1/tears/auth/change-password"
    );

    @Override
    protected boolean shouldNotFilter(
            HttpServletRequest request
    ) {

        String path = request.getServletPath();

        if (path.startsWith("/api/v1/tears/auth/")) {
            return AUTHENTICATED_AUTH_PATHS.stream().noneMatch(path::startsWith);
        }

        return path.startsWith("/chat");
    }
}