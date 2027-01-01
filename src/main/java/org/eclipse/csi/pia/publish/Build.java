package org.eclipse.csi.pia.publish;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;
import org.eclipse.csi.pia.identity.TokenSource;
import org.eclipse.csi.pia.service.PiaClient;

/**
 * What only Maven and its process know about a run.
 *
 * @param executions the settings of every execution of the goal, in the order of the build
 * @param projects all projects that Maven knows, in the order of the build
 * @param root the folder of the root project. Messages show each file relative to it
 * @param otherRoot why the list of the root project does not count, or nothing if it does
 * @param leftOutModules the modules without which an SBOM of the whole product may be incomplete
 * @param offline whether Maven was told to use no network
 * @param snapshot tells whether a version is a SNAPSHOT version
 * @param warnings what is probably a mistake in the POMs or in {@code settings.xml}, but stops nothing
 * @param connector creates what needs a connection
 */
public record Build(
        List<ProjectSettings> executions,
        List<KnownProject> projects,
        Path root,
        Optional<String> otherRoot,
        List<String> leftOutModules,
        boolean offline,
        Predicate<String> snapshot,
        List<Problem> warnings,
        Connector connector) {
    /** Creates what needs a connection, because only the package {@code maven} knows the proxies. */
    public interface Connector {
        /**
         * Finds out how to obtain the token, without obtaining it.
         *
         * @param connection settings without a problem
         * @return the only way that the publication uses
         */
        TokenSource tokenSource(ConnectionSettings connection);

        /**
         * Prepares the calls to PIA and to the token service. The publication asks for this once, directly before the
         * first token, and never in a dry run.
         *
         * @param connection settings without a problem
         * @param source the way to the token
         * @return the client for the configured installation
         */
        PiaClient client(ConnectionSettings connection, TokenSource source);
    }
}
