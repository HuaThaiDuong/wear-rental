package com.rentwear.security;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Arrays;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.firewall.RequestRejectedHandler;
import org.springframework.security.web.firewall.StrictHttpFirewall;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.CorsFilter;

import com.rentwear.common.ErrorResponse;

import jakarta.servlet.http.HttpServletResponse;
import tools.jackson.databind.ObjectMapper;

/**
 * Đăng nhập bằng JWT (HS256, khóa app.jwt.secret), không session.
 * Luật đường dẫn theo contract auth mục 2: chỉ GET danh mục/sản phẩm/cửa hàng/ảnh là public.
 * Lỗi 401/403 ở tầng filter (GlobalExceptionHandler không bắt được) trả JSON { code, message }.
 */
@Configuration
@EnableConfigurationProperties(SecurityProperties.class)
public class SecurityConfig {
    private static final String[] SWAGGER = {"/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"};

    private final SecretKey jwtKey;
    private final ObjectMapper objectMapper;

    public SecurityConfig(@Value("${app.jwt.secret}") String secret, ObjectMapper objectMapper) {
        this.jwtKey = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        this.objectMapper = objectMapper;
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, SecurityProperties props) throws Exception {
        // Có token nhưng hỏng/sai chữ ký/hết hạn → OAuth2AuthenticationException; không gửi token → lỗi khác
        AuthenticationEntryPoint unauthorized = (request, response, ex) -> {
            if (isRevoked(ex)) {
                writeError(response, HttpStatus.UNAUTHORIZED, "TOKEN_REVOKED",
                        "Phiên đăng nhập đã hết hiệu lực, vui lòng đăng nhập lại");
                return;
            }
            writeError(response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED",
                    ex instanceof OAuth2AuthenticationException
                            ? "Phiên đăng nhập đã hết hạn hoặc không hợp lệ"
                            : "Vui lòng đăng nhập");
        };
        AccessDeniedHandler forbidden = (request, response, ex) -> writeError(response,
                HttpStatus.FORBIDDEN, "FORBIDDEN", "Bạn không có quyền thực hiện thao tác này");

        http
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                // Dùng CorsConfig có sẵn, để preflight và lỗi 401/403 vẫn có header CORS
                .cors(Customizer.withDefaults())
                // Sau CorsFilter: lỗi 429 thiếu header CORS thì trình duyệt báo "Không kết nối được máy chủ".
                // Tạo tại đây, không phải @Component: Spring Boot sẽ gắn thêm một lần ngoài chuỗi bảo mật
                .addFilterAfter(new RateLimitFilter(props, new RateLimiter(Clock.systemUTC()), objectMapper),
                        CorsFilter.class)
                .headers(h -> h
                        // Sau Render app chỉ thấy http, mặc định của Spring sẽ không gửi HSTS
                        .httpStrictTransportSecurity(hsts -> hsts.requestMatcher(AnyRequestMatcher.INSTANCE))
                        .referrerPolicy(r -> r.policy(ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=()"))
                        // Swagger UI cần chạy script
                        .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                                new NegatedRequestMatcher(new OrRequestMatcher(Arrays.stream(SWAGGER)
                                        .map(PathPatternRequestMatcher::pathPattern).toArray(RequestMatcher[]::new))),
                                new StaticHeadersWriter("Content-Security-Policy",
                                        "default-src 'none'; frame-ancestors 'none'"))))
                // Xét từ trên xuống, dòng đầu tiên khớp thì áp dụng
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login",
                                "/api/auth/forgot-password", "/api/auth/reset-password").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/categories/**", "/api/products/**",
                                "/api/stores/**", "/api/health", "/images/**",
                                "/api/occasions/**", "/api/policies/**").permitAll()
                        .requestMatchers(SWAGGER).permitAll()
                        .requestMatchers("/error").permitAll()
                        // VNPay gọi IPN và đưa khách về return, không có token; PaymentService tự kiểm chữ ký
                        .requestMatchers(HttpMethod.GET, "/api/payments/vnpay/ipn",
                                "/api/payments/vnpay/return").permitAll()
                        // Giỏ, đơn, yêu thích, lịch thử, mã giảm giá, chat chỉ cho khách; phải đứng trước luật /api/me/**
                        .requestMatchers("/api/me/cart", "/api/me/cart/**",
                                "/api/me/orders", "/api/me/orders/**", "/api/me/wishlist/**",
                                "/api/me/fittings/**", "/api/me/vouchers/**", "/api/me/chat/**").hasRole("CUSTOMER")
                        .requestMatchers("/api/me", "/api/me/**").authenticated()
                        .requestMatchers("/api/staff/**").hasAnyRole("STAFF", "ADMIN")
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter()))
                        .authenticationEntryPoint(unauthorized))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(unauthorized)
                        .accessDeniedHandler(forbidden));
        return http.build();
    }

    /**
     * Luật mặc định của Spring, thêm: tham số không được có ký tự 0 (%00). PostgreSQL không nhận ký tự này và có khi ngắt
     * luôn kết nối. Body JSON chặn ở NullCharacterRejectingDeserializer.
     */
    @Bean
    StrictHttpFirewall httpFirewall() {
        StrictHttpFirewall firewall = new StrictHttpFirewall();
        // null: tham số không có dấu "="
        firewall.setAllowedParameterValues(value -> value == null || value.indexOf('\0') < 0);
        return firewall;
    }

    // Bị từ chối ngay ở tầng filter (vd %00 trong đường dẫn). Trong controller thì GlobalExceptionHandler lo
    @Bean
    RequestRejectedHandler requestRejectedHandler() {
        return (request, response, ex) -> writeError(response, HttpStatus.BAD_REQUEST, "BAD_REQUEST",
                "Dữ liệu gửi lên không hợp lệ");
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JwtEncoder jwtEncoder() {
        return NimbusJwtEncoder.withSecretKey(jwtKey).build();
    }

    // Nhận service qua tham số, không qua constructor: constructor thì vòng phụ thuộc với JwtEncoder/PasswordEncoder
    @Bean
    JwtDecoder jwtDecoder(TokenVersionService tokenVersions) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(jwtKey).macAlgorithm(MacAlgorithm.HS256).build();
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefault(),
                new TokenVersionValidator(tokenVersions)));
        return decoder;
    }

    // Spring bọc lỗi của validator thành InvalidBearerTokenException (mã invalid_token), lỗi gốc nằm ở cause
    private static boolean isRevoked(AuthenticationException ex) {
        return ex.getCause() instanceof JwtValidationException invalid && invalid.getErrors().stream()
                .anyMatch(e -> TokenVersionValidator.TOKEN_REVOKED.equals(e.getErrorCode()));
    }

    // Claim "role" (vd "ADMIN") → quyền "ROLE_ADMIN", để dùng hasRole("ADMIN")
    private static JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter roles = new JwtGrantedAuthoritiesConverter();
        roles.setAuthoritiesClaimName("role");
        roles.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(roles);
        return converter;
    }

    private void writeError(HttpServletResponse response, HttpStatus status, String code, String message)
            throws IOException {
        response.setStatus(status.value());
        response.setContentType("application/json;charset=UTF-8");
        objectMapper.writeValue(response.getOutputStream(), new ErrorResponse(code, message));
    }
}
