package com.example.campusmarket.auth;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.MethodParameter;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Lets controllers declare {@code CurrentUser} (required) or {@code Optional<CurrentUser>} (public endpoints). */
@Configuration
class CurrentUserResolver implements HandlerMethodArgumentResolver, WebMvcConfigurer {

    @Override
    public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(this);
    }

    @Override
    public boolean supportsParameter(MethodParameter p) {
        return p.nestedIfOptional().getNestedParameterType() == CurrentUser.class;
    }

    @Override
    public Object resolveArgument(MethodParameter p, ModelAndViewContainer mav, NativeWebRequest req,
            WebDataBinderFactory binder) {
        CurrentUser user = null;
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken t) {
            user = new CurrentUser(UUID.fromString(t.getToken().getSubject()), t.getToken().getExpiresAt());
        }
        if (p.getParameterType() == Optional.class) {
            return Optional.ofNullable(user);
        }
        if (user == null) {
            // The filter chain should have rejected this already; fail loudly if a route is misconfigured.
            throw new IllegalStateException("Authenticated endpoint reached without a token");
        }
        return user;
    }
}
