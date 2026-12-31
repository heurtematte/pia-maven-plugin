package org.example;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.Collection;
import java.util.Collections;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.apache.maven.AbstractMavenLifecycleParticipant;
import org.apache.maven.execution.MavenSession;

/** Looks for a token in the properties and in every object that the session of Maven can reach, after the publication. */
public final class TokenFinder extends AbstractMavenLifecycleParticipant {
    private static final Pattern TOKEN = Pattern.compile("eyJ[A-Za-z0-9_-]+\\.eyJ[A-Za-z0-9_-]+\\.");

    private final Set<Object> seen = Collections.newSetFromMap(new IdentityHashMap<>());
    private final Deque<Object> waiting = new ArrayDeque<>();
    private int texts;
    private int tokens;

    @Override
    public void afterSessionEnd(MavenSession session) {
        add(System.getProperties());
        add(session);
        while (!waiting.isEmpty()) {
            look(waiting.remove());
        }
        System.out.println("[INFO] Token finder: " + tokens + " of " + (texts > 1000 ? "many" : "few") + " texts");
    }

    private void add(Object object) {
        if (object != null && seen.add(object)) {
            waiting.add(object);
        }
    }

    private void look(Object object) {
        if (object instanceof CharSequence) {
            texts++;
            tokens += TOKEN.matcher(object.toString()).find() ? 1 : 0;
        } else if (object instanceof Map) {
            ((Map<?, ?>) object).forEach((key, value) -> {
                add(key);
                add(value);
            });
        } else if (object instanceof Collection) {
            ((Collection<?>) object).forEach(this::add);
        } else if (object instanceof Object[]) {
            for (int i = 0; i < Array.getLength(object); i++) {
                add(Array.get(object, i));
            }
        } else if (object.getClass().getName().matches("org\\.(apache\\.maven|eclipse)\\..*")) {
            for (Class<?> type = object.getClass(); type != Object.class && type != null; type = type.getSuperclass()) {
                for (Field field : type.getDeclaredFields()) {
                    addValue(field, object);
                }
            }
        }
    }

    private void addValue(Field field, Object object) {
        if (field.getType().isPrimitive() || Modifier.isStatic(field.getModifiers())) {
            return;
        }
        try {
            field.setAccessible(true);
            add(field.get(object));
        } catch (Exception e) {
            // Java protects its own classes. The plugin can store nothing there.
        }
    }
}
