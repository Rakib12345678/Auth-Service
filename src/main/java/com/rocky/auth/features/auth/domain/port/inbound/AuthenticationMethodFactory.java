package com.rocky.auth.features.auth.domain.port.inbound;

import com.rocky.auth.features.auth.domain.exception.AuthenticationException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;

@Component
@RequiredArgsConstructor
public class AuthenticationMethodFactory {

    private final List<AuthenticationMethod> methods;

    public AuthenticationMethod resolve(AuthenticationRequest request) {
        return methods.stream()
                .filter(m -> m.supports(request))
                .min(Comparator.comparingInt(AuthenticationMethod::priority))
                .orElseThrow(() -> new AuthenticationException(
                        "No authentication method found for: " + request.authMethod()));
    }
}