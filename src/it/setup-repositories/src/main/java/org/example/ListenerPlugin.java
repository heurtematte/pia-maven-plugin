package org.example;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import org.apache.maven.execution.ExecutionListener;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.AbstractMojo;

/** Puts its own listener in front of the one that it finds, and hands every event on. */
public final class ListenerPlugin extends AbstractMojo {
    private MavenSession session;

    @Override
    public void execute() {
        ExecutionListener before = session.getRequest().getExecutionListener();
        Object listener = Proxy.newProxyInstance(
                ExecutionListener.class.getClassLoader(),
                new Class<?>[] {ExecutionListener.class},
                (proxy, method, arguments) -> {
                    if (method.getName().equals("sessionEnded")) {
                        System.out.println("[INFO] The listener of another plugin hands on: sessionEnded");
                    }
                    try {
                        return method.invoke(before, arguments);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
        session.getRequest().setExecutionListener((ExecutionListener) listener);
    }
}
