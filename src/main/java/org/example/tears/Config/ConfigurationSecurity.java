package org.example.tears.Config;


import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import java.io.IOException;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class ConfigurationSecurity {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;

    public ConfigurationSecurity(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {

        http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth

                        // ================= SWAGGER =================
                        .requestMatchers(
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/",
                                "/extract-istimara/**",
                                "/chat"
                        ).permitAll()

                        // ================= AUTH =================
                        .requestMatchers(
                                "/api/v1/tears/auth/dev/admin-token"
                        ).permitAll()

                        // ================= AUTH (محمية) =================
                        // حذف مستخدم برقم الجوال: للأدمن فقط (كان مفتوحًا للجميع)
                        .requestMatchers("/api/v1/tears/auth/dev/delete/**").hasRole("ADMIN")
                        // تغيير كلمة المرور يتطلب توكن دخول صالحًا
                        .requestMatchers("/api/v1/tears/auth/change-password").authenticated()

                        // ================= AUTH =================
                        .requestMatchers("/api/v1/tears/auth/**").permitAll()

                        // ================= CONTENT (TERMS / PRIVACY / FAQS) =================
                        .requestMatchers("/api/v1/tears/content/**").permitAll()

                        // ================= PUBLIC CAR DATA =================
                        .requestMatchers(
                                        "/api/v1/tears/cars/brands",
                                        "/api/v1/tears/cars/brands/**",
                                        "/api/v1/tears/service-request/availability",
                                        "/api/v1/tears/cars/brands/search",
                                        "/api/v1/tears/cars/models/search",
                                        "/api/v1/tears/cars/filter"
                        ).permitAll()

                        // ================= USERS (حساسة) =================
                        // الترقية إلى أدمن للأدمن فقط؛ والحذف لمستخدم مسجّل (الملكية تُفحص في UserService)
                        .requestMatchers("/api/v1/tears/users/dev/make-admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/tears/users/delete/**").authenticated()

                        // ================= ISTIMARA (اختبار OpenAI بتكلفة) =================
                        .requestMatchers("/api/vehicles/test-openai").hasRole("ADMIN")

                        // ================= COUPONS =================
                        // لم تعد مفتوحة للجميع: الإدارة ADMIN، والعميل CUSTOMER؛ والتفصيل لكل عملية
                        // بـ @PreAuthorize في CouponController (عمليات الإدارة خارج /admin مثل /new و/update).
                        .requestMatchers("/api/v1/tears/coupons/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/tears/coupons/customer/**").hasRole("CUSTOMER")
                        .requestMatchers("/api/v1/tears/coupons/**").authenticated()

                        // Moyasar server callbacks and browser return pages are public.
                        .requestMatchers(
                                "/api/v1/tears/payment/moyasar/callback",
                                "/api/v1/tears/payment/final/callback",
                                "/api/v1/tears/payment/webhook",
                                "/api/v1/tears/payment/success",
                                "/api/v1/tears/payment/cancel"
                        ).permitAll()

                        .requestMatchers("/api/v1/tears/payment/**")
                        .hasRole("CUSTOMER")

                        // ================= WALLET =================
                        // الإيداع التجريبي (رصيد بلا دفع حقيقي) للأدمن فقط، وبقية المحفظة للعميل
                        .requestMatchers("/api/v1/tears/wallet/deposit/test")
                        .hasRole("ADMIN")
                        .requestMatchers("/api/v1/tears/wallet/**")
                        .hasRole("CUSTOMER")

                        // ================= USER =================
                        .requestMatchers(
                                "/api/v1/tears/users/customer/**",
                                "/api/v1/tears/users/employee/**",
                                "/api/v1/tears/users/notifications",
                                "/api/v1/tears/users/change-phone/**"
                        ).authenticated()

                        // ================= CUSTOMER =================
                        .requestMatchers(
                                "/api/v1/tears/customer/**",
                                "/api/v1/tears/cars/my-car",
                                "/api/v1/tears/cars/register/**",
                                "/api/v1/tears/service-request/**",
                                "/api/v1/tears/cars/update/**",
                                "/api/v1/tears/cars/delete/**",
                                "/api/v1/tears/cars/details/**",
                                "/api/v1/tears/cars/extract-owner",
                                "/api/v1/tears/location/**",
                                "/api/v1/tears/cars/extract-user-name"

                        ).hasRole("CUSTOMER")

                        // ================= EMPLOYEE =================
                        .requestMatchers("/api/v1/tears/employee/**")
                        .hasRole("EMPLOYEE")

                        // ================= PRICING =================
                        .requestMatchers("/api/v1/tears/pricing/**")
                        .hasRole("EMPLOYEE")

                        // ================= ADMIN =================
                        .requestMatchers(
                                "/api/v1/tears/admin/**",
                                "/api/v1/tears/dashboard/admin/**",
                                "/admin/payment-settings/**"
                        ).hasRole("ADMIN")

                        // ================= STATIC =================
                        .requestMatchers("/uploads/**","brands/**", "/carimage/**").permitAll()

                        .anyRequest().authenticated()
                )
                // بدون توكن = 401 (كان 403 لعدم وجود entry point)، وبدون صلاحية = 403
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) ->
                                writeError(request, response, HttpServletResponse.SC_UNAUTHORIZED, "UNAUTHENTICATED"))
                        .accessDeniedHandler((request, response, deniedException) ->
                                writeError(request, response, HttpServletResponse.SC_FORBIDDEN, "ACCESS_DENIED"))
                )
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /** نفس صيغة أخطاء JwtAuthenticationFilter مع الرسالة الموحدة (ApiErrorWriter). */
    static void writeError(jakarta.servlet.http.HttpServletRequest request, HttpServletResponse response,
                           int status, String error) throws IOException {
        org.example.tears.Api.ApiErrorWriter.write(request, response, status, error);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
