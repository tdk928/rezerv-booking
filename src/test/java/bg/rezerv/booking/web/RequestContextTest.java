package bg.rezerv.booking.web;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import bg.rezerv.booking.web.error.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;

class RequestContextTest {

    @Test
    void requireClient_okWhenClientRolePresent() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(ContextHeaders.USER_ID, "42");
        request.addHeader(ContextHeaders.USER_ROLES, "CLIENT");

        RequestContext ctx = RequestContext.requireClient(request);

        assertEquals(42L, ctx.userId());
        assertTrue(ctx.hasRole("CLIENT"));
    }

    @Test
    void requireClient_forbiddenWithoutClientRole() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader(ContextHeaders.USER_ID, "7");
        request.addHeader(ContextHeaders.USER_ROLES, "OWNER");

        ApiException ex = assertThrows(ApiException.class, () -> RequestContext.requireClient(request));
        assertEquals(HttpStatus.FORBIDDEN, ex.status());
        assertEquals("FORBIDDEN", ex.code());
    }

    @Test
    void requireClient_unauthorizedWithoutUser() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        ApiException ex = assertThrows(ApiException.class, () -> RequestContext.requireClient(request));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.status());
    }
}
