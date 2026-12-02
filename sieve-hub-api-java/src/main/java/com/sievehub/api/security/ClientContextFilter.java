package com.sievehub.api.security;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import com.sievehub.isolation.ClientContext;
import com.sievehub.isolation.model.ClientId;

/**
 * Runs an authenticated request inside {@link ClientContext} of the token's subject. This is the
 * only place where the API decides which client a request acts for.
 */
public class ClientContextFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (!(authentication instanceof JwtAuthenticationToken token)) {
            chain.doFilter(request, response);
            return;
        }
        try {
            ClientContext.runAs(ClientId.of(token.getToken().getSubject()), () -> {
                try {
                    chain.doFilter(request, response);
                } catch (IOException | ServletException e) {
                    throw new CheckedFilterException(e);
                }
            });
        } catch (CheckedFilterException e) {
            if (e.getCause() instanceof IOException io) {
                throw io;
            }
            throw (ServletException) e.getCause();
        }
    }

    private static final class CheckedFilterException extends RuntimeException {
        CheckedFilterException(Exception cause) {
            super(cause);
        }
    }
}
