package org.eclipse.csi.pia.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.Serializable;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;

/** 001, FR-007, FR-009 and FR-011. */
class IdentityTokenTest {
    private final IdentityToken token = new IdentityToken("secret.7f3a.91c4", "the source", List.of("one", "two"));

    @Test
    void neverPrintsItself() {
        assertEquals("identity token (not shown)", token.toString());
        assertEquals("[identity token (not shown)]", List.of(token).toString());
        assertFalse(Serializable.class.isAssignableFrom(IdentityToken.class));
    }

    /** Everything that another class can see of a token. */
    @Test
    void offersOnlyItsAudiencesForAMessage() {
        Set<String> visible = new TreeSet<>();
        for (Method method : IdentityToken.class.getDeclaredMethods()) {
            if (Modifier.isPublic(method.getModifiers())) {
                visible.add(method.getName());
            }
        }

        assertEquals(Set.of("audiences", "forget", "source", "toString", "value"), visible);
        assertEquals(0, IdentityToken.class.getConstructors().length);
        assertEquals(List.of("one", "two"), token.audiences());
    }

    @Test
    void forgetsItsValue() {
        assertEquals("secret.7f3a.91c4", token.value());

        token.forget();

        assertThrows(IllegalStateException.class, token::value);
        assertEquals("the source", token.source());
        assertEquals(List.of("one", "two"), token.audiences());
    }
}
