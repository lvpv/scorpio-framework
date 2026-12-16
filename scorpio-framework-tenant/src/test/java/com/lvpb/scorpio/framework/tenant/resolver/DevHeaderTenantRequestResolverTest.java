package com.lvpb.scorpio.framework.tenant.resolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;

class DevHeaderTenantRequestResolverTest {

    private final DevHeaderTenantRequestResolver resolver = new DevHeaderTenantRequestResolver();

    @Test
    void parsesValidHeader() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("X-Tenant-Id")).thenReturn("42");
        assertThat(resolver.resolve(request)).isEqualTo(42L);
    }

    @Test
    void rejectsBlankOrNonNumeric() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getHeader("X-Tenant-Id")).thenReturn("abc");
        assertThat(resolver.resolve(request)).isNull();
        when(request.getHeader("X-Tenant-Id")).thenReturn("  ");
        assertThat(resolver.resolve(request)).isNull();
    }
}
