package org.eclipse.csi.pia.maven;

import java.lang.reflect.Field;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.maven.execution.MavenSession;
import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugin.MojoExecution;
import org.apache.maven.plugin.descriptor.PluginDescriptor;
import org.apache.maven.plugin.logging.SystemStreamLog;
import org.apache.maven.project.MavenProject;

/** Runs the goal as Maven does, but without Maven. */
final class Goal {
    private Goal() {}

    /** Prepares the goal for one project. The class can come from another class loader than this one. */
    static AbstractMojo in(
            Class<?> goal,
            PluginDescriptor descriptor,
            String executionId,
            MavenSession session,
            MavenProject project,
            Lines lines)
            throws ReflectiveOperationException {
        AbstractMojo mojo = (AbstractMojo)
                goal.asSubclass(AbstractMojo.class).getConstructor().newInstance();
        MavenSession own = session.clone();
        own.setCurrentProject(project);
        MojoExecution execution = Models.execution(descriptor, executionId);
        set(mojo, "project", project);
        set(mojo, "session", own);
        set(mojo, "execution", execution);
        mojo.setPluginContext(own.getPluginContext(descriptor, project));
        mojo.setLog(lines);
        return mojo;
    }

    private static void set(AbstractMojo mojo, String field, Object value) throws ReflectiveOperationException {
        Field target = mojo.getClass().getDeclaredField(field);
        target.setAccessible(true);
        target.set(mojo, value);
    }

    /** The log of Maven, which keeps its lines. */
    static class Lines extends SystemStreamLog {
        private final List<String> all = new CopyOnWriteArrayList<>();

        @Override
        public void info(CharSequence line) {
            all.add("INFO " + line);
        }

        @Override
        public void warn(CharSequence line) {
            all.add("WARNING " + line);
        }

        @Override
        public void debug(CharSequence line) {
            all.add("DEBUG " + line);
        }

        @Override
        public void error(CharSequence line) {
            all.add("ERROR " + line);
        }

        List<String> all() {
            return Collections.unmodifiableList(all);
        }

        /** Without the lines that only {@code -X} shows. */
        List<String> usual() {
            return all.stream().filter(line -> !line.startsWith("DEBUG ")).toList();
        }
    }
}
