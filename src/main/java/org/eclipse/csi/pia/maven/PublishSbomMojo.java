package org.eclipse.csi.pia.maven;

import org.apache.maven.plugin.AbstractMojo;
import org.apache.maven.plugins.annotations.LifecyclePhase;
import org.apache.maven.plugins.annotations.Mojo;
import org.apache.maven.plugins.annotations.Parameter;
import org.codehaus.plexus.configuration.PlexusConfiguration;

/**
 * Publishes existing CycloneDX SBOMs to a PIA installation. The CI job authenticates with its identity token.
 *
 * <p>The goal sends nothing while it runs. The upload comes after all goals of the Maven run, and only if every
 * project has succeeded.
 */
@Mojo(name = "publish-sbom", defaultPhase = LifecyclePhase.DEPLOY, threadSafe = true)
public class PublishSbomMojo extends AbstractMojo {
    // The on/off options and the time limits are texts, and the list of SBOMs is raw configuration, because Maven
    // converts a wrong value without a word, or fails before the goal can look at skip (research.md, R5).

    /**
     * Base address of the PIA installation, such as {@code https://pia.example.org}. If no POM sets it, the environment
     * variable {@code PIA_ENDPOINT} counts. The command line cannot set it.
     */
    @Parameter
    private String endpoint;

    /**
     * Audience of the identity token, exactly as the PIA installation expects it. If no POM sets it, the environment
     * variable {@code PIA_AUDIENCE} counts. The command line cannot set it.
     */
    @Parameter
    private String audience;

    /**
     * Whether a build publishes the SBOMs that this project selects: {@code true} or {@code false}. A direct call of
     * the goal does not need it. The command line cannot set it.
     */
    @Parameter(defaultValue = "false")
    private String enabled;

    /**
     * Leaves out this project and the SBOMs that belong to it: {@code true} or {@code false}. This option comes before
     * all others.
     */
    @Parameter(property = "pia.skip", defaultValue = "false")
    private String skip;

    /** Leaves out every SBOM whose product version is a SNAPSHOT version: {@code true} or {@code false}. */
    @Parameter(property = "pia.skipSnapshots", defaultValue = "false")
    private String skipSnapshots;

    /**
     * Makes all local checks and shows what a publication would send, but obtains no token and sends nothing:
     * {@code true} or {@code false}. It works without {@code enabled} and without a network.
     */
    @Parameter(property = "pia.dryRun", defaultValue = "false")
    private String dryRun;

    /**
     * The SBOMs to publish. Each {@code sbom} in the list has a {@code file}, which is a path or a pattern such as
     * {@code **}{@code /target/bom.json}, and can have a {@code productName}, a {@code productVersion} and a
     * {@code latest} of its own. In a project with a single module, the default is the file {@code bom.json} in the
     * build folder. The command line cannot set the list.
     */
    @Parameter
    private PlexusConfiguration sboms;

    /**
     * Whether PIA is asked to mark the SBOMs as the latest version of their products: {@code true} or {@code false}.
     * Use {@code false} for a maintenance release of an older version.
     */
    @Parameter(property = "pia.latest", defaultValue = "true")
    private String latest;

    /**
     * Product name of the SBOMs that this project selects. The default is the artifactId of the project to which an
     * SBOM belongs. A name from a parent POM is ignored.
     */
    @Parameter(property = "pia.productName")
    private String productName;

    /**
     * Product version of the SBOMs that this project selects. The default is the version of the project to which an SBOM
     * belongs. A version from a parent POM is ignored.
     */
    @Parameter(property = "pia.productVersion")
    private String productVersion;

    /**
     * Where the identity token comes from: {@code request}, {@code env:NAME} or {@code file:PATH}. Never write the token
     * itself here. Without this option, the plugin asks the CI platform for a token, or reads the environment variable
     * {@code PIA_ID_TOKEN} if the platform offers none.
     */
    @Parameter(property = "pia.tokenSource")
    private String tokenSource;

    /** Time limit in seconds until a connection is ready, for each attempt. A whole number greater than 0. */
    @Parameter(property = "pia.connectTimeoutSeconds", defaultValue = "10")
    private String connectTimeoutSeconds;

    /**
     * Time limit in seconds to send a request and to receive the complete answer, for each attempt. A whole number
     * greater than 0.
     */
    @Parameter(property = "pia.answerTimeoutSeconds", defaultValue = "120")
    private String answerTimeoutSeconds;

    /**
     * Only for tests: allows an address without encryption if the server runs on the same machine. {@code true} or
     * {@code false}.
     */
    @Parameter(property = "pia.allowHttpOnLoopback", defaultValue = "false")
    private String allowHttpOnLoopback;

    @Override
    public void execute() {
        getLog().info("This version of the plugin does not publish anything yet.");
    }
}
