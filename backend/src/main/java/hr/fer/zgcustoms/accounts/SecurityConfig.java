package hr.fer.zgcustoms.accounts;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.web.DefaultOAuth2AuthorizationRequestResolver;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfig {
    @Bean
    SecurityFilterChain security(HttpSecurity http, Accounts accounts,
            ObjectProvider<ClientRegistrationRepository> registrations) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/api/service-types", "/actuator/health/**", "/error").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/webhooks/stripe").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/auth/login/**", "/api/auth/callback/**",
                        "/api/auth/csrf", "/api/auth/provider").permitAll()
                .requestMatchers(HttpMethod.GET, "/api/vehicles").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/vehicles").authenticated()
                .requestMatchers(HttpMethod.DELETE, "/api/vehicles/*").authenticated()
                .requestMatchers(HttpMethod.GET, "/api/workshops/*/subscription").authenticated()
                .requestMatchers(HttpMethod.POST, "/api/workshops/*/subscription/checkout-session",
                        "/api/workshops/*/subscription/portal-session").authenticated()
                .requestMatchers("/api/auth/**", "/api/onboarding/mine", "/api/me",
                        "/api/workshop-applications", "/api/workshops", "/api/workshops/*/membership-requests",
                        "/api/workshops/*/mechanics", "/api/workshops/*/memberships/*",
                        "/api/membership-requests/*/decision", "/api/admin/workshop-applications",
                        "/api/admin/workshop-applications/*/decision").authenticated()
                .anyRequest().denyAll())
            .csrf(csrf -> csrf.ignoringRequestMatchers("/api/service-types", "/api/webhooks/stripe"))
            .exceptionHandling(errors -> errors.authenticationEntryPoint(
                    (request, response, exception) -> response.sendError(401)))
            .requestCache(cache -> cache.disable())
            .logout(logout -> logout.logoutUrl("/api/auth/logout")
                    .deleteCookies("JSESSIONID")
                    .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));

        var clients = registrations.getIfAvailable();
        if (clients != null) {
            var delegate = new OidcUserService();
            var authorization = new DefaultOAuth2AuthorizationRequestResolver(clients, "/api/auth/login");
            authorization.setAuthorizationRequestCustomizer(request ->
                    request.additionalParameters(parameters -> parameters.put("prompt", "select_account")));
            http.oauth2Login(login -> login
                    .authorizationEndpoint(endpoint -> endpoint.authorizationRequestResolver(authorization))
                    .redirectionEndpoint(endpoint -> endpoint.baseUri("/api/auth/callback/*"))
                    .userInfoEndpoint(info -> info.oidcUserService(request -> {
                        var identity = delegate.loadUser(request);
                        try {
                            if (accounts.resolve(identity).status() == Accounts.Status.DEACTIVATED) {
                                throw new DisabledException("Account disabled");
                            }
                            return identity;
                        } catch (RuntimeException ex) {
                            throw new OAuth2AuthenticationException(new OAuth2Error("account_unavailable"), ex);
                        }
                    }))
                    .defaultSuccessUrl("/", true)
                    .failureHandler((request, response, exception) -> {
                        var session = request.getSession(false);
                        if (session != null) {
                            session.invalidate();
                        }
                        response.sendRedirect("/?login=failed");
                    }));
        }
        return http.build();
    }
}
