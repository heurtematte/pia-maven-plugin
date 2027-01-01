package org.eclipse.csi.pia.publish;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import org.eclipse.csi.pia.identity.AudienceHost;
import org.eclipse.csi.pia.identity.TokenFailure;
import org.eclipse.csi.pia.identity.TokenSource;
import org.eclipse.csi.pia.publish.SelectedSbom.State;
import org.eclipse.csi.pia.service.Outcome;
import org.eclipse.csi.pia.text.Text;
import org.eclipse.csi.pia.text.Unexpected;

/** The words of the messages. The facts in them are those of {@code messages.md}. */
final class Report {
    private static final String MAY_HAVE_BEEN_STORED =
            "The SBOM may have been stored. Publishing it again may duplicate it, and another file under this name and"
                    + " version may replace it.";
    private static final String WHETHER_STORED =
            " whether the SBOM has been stored. To publish again, send the same file.";

    private Report() {}

    // Before the first token

    /** One message for all problems. Two equal ones come from the same place, so they appear once. */
    static List<String> refused(List<Problem> problems) {
        Set<Problem> different = new LinkedHashSet<>(problems);
        List<String> lines = new ArrayList<>();
        lines.add("No SBOM was sent. The plugin found " + different.size()
                + (different.size() == 1 ? " problem" : " problems") + " before it obtained a token:");
        int number = 0;
        for (Problem problem : different) {
            number++;
            lines.add("  " + number + ". " + sentence(problem));
            lines.add("     " + problem.correction());
        }
        return lines;
    }

    private static String sentence(Problem problem) {
        String place = problem.place().isEmpty() ? "" : " (" + problem.place() + ")";
        return problem.subject() + place + ": " + problem.what() + ".";
    }

    /** Something that is probably a mistake. Many modules can inherit it from one place, so it appears once. */
    static void warnings(List<Problem> warnings, Console console) {
        for (Problem warning : new LinkedHashSet<>(warnings)) {
            console.warn(sentence(warning) + " " + warning.correction());
        }
    }

    /** Without the value, because an ignored one can be anything, also a token. */
    static void ignored(List<OptionValue> names, Console console) {
        for (OptionValue name : names) {
            console.info("The product " + (name.name().equals("productName") ? "name" : "version") + " from "
                    + name.place() + " is ignored. No project inherits it, so only the project's own POM or the command"
                    + " line can set it.");
        }
    }

    /** What this build cannot publish, or not completely, because Maven was not started for all projects. */
    static void limits(Build build, Console console) {
        build.otherRoot()
                .ifPresent(reason -> console.info("The list of the root project does not count, because " + reason
                        + ". Only what a module selects in its own POM counts."));
        if (!build.leftOutModules().isEmpty()) {
            console.warn("This build leaves out modules: " + String.join(", ", build.leftOutModules())
                    + ". An SBOM of the whole product may be incomplete.");
        }
    }

    /** Everything that a person needs to see before the plugin sends anything. */
    static void overview(
            ConnectionSettings connection,
            TokenSource source,
            List<SelectedSbom> sboms,
            boolean dryRun,
            Console console) {
        List<SelectedSbom> ready = with(State.READY, sboms);
        String number = ready.size() == 1 ? "1 SBOM" : ready.size() + " SBOMs";
        console.info((dryRun ? "Dry run: this would publish " : "Publishing ") + number + " to PIA");
        String endpoint = connection.endpoint().value();
        console.info("  Address:  " + endpoint + " (" + connection.endpoint().place() + ")");
        String audience = connection.audience().value();
        console.info("  Audience: " + Text.name(audience) + " ("
                + connection.audience().place() + ")");
        String otherHost = AudienceHost.other(audience, endpoint);
        if (!otherHost.isEmpty()) {
            console.warn("The audience " + Text.name(audience) + " names another host than the address " + endpoint
                    + ". Check that both belong to the same installation of PIA.");
        }
        console.info("  Token:    " + source.description());
        for (int index = 0; index < ready.size(); index++) {
            console.info("  " + (index + 1) + ". " + ready.get(index).shownFile());
            facts(ready.get(index), console);
        }
        for (SelectedSbom sbom : with(State.LEFT_OUT, sboms)) {
            console.info("  Left out (" + sbom.reason() + "): " + sbom.shownFile());
            if (sbom.isRead()) {
                facts(sbom, console);
            }
        }
    }

    /** The end of a publication that only shows something. */
    static List<String> nothingSent(boolean dryRun) {
        return dryRun
                ? List.of(
                        "Dry run: nothing was sent, and no token was obtained.",
                        "Not checked: whether PIA accepts the identity, whether the products are registered,",
                        "and whether PIA can be reached.")
                : List.of("Nothing was sent, because every selected SBOM is left out.");
    }

    private static List<SelectedSbom> with(State state, List<SelectedSbom> sboms) {
        return sboms.stream().filter(sbom -> sbom.state() == state).toList();
    }

    private static void facts(SelectedSbom sbom, Console console) {
        console.info("     SHA-256 " + sbom.checked().sha256() + ", " + sbom.size() + " bytes, CycloneDX "
                + Text.name(sbom.checked().specVersion()));
        console.info("     Product " + shown(sbom.productName()));
        console.info("     Version " + shown(sbom.productVersion()));
        console.info("     Asks PIA " + (sbom.latest() ? "" : "not ") + "to mark it as the latest version");
        String statedName = sbom.checked().statedName();
        if (differs(statedName, sbom.productName())) {
            String line = sbom.shownFile() + ": the SBOM states the name " + Text.name(statedName)
                    + ", and the configured one is "
                    + Text.name(sbom.productName().value()) + ".";
            Optional<ProjectSettings.Project> owner = sbom.owner();
            if (owner.filter(project -> project.artifactId().equals(statedName)).isPresent()) {
                console.info("     " + line);
            } else {
                console.warn(line
                        + owner.map(project -> " The project " + project + " has another artifactId too")
                                .orElse(" It belongs to no project of this build")
                        + ", so this may be the wrong SBOM.");
            }
        }
        String statedVersion = sbom.checked().statedVersion();
        if (differs(statedVersion, sbom.productVersion())) {
            console.warn(sbom.shownFile() + ": the SBOM states the version " + Text.name(statedVersion)
                    + ", but the configured one is "
                    + Text.name(sbom.productVersion().value()) + ".");
        }
    }

    private static boolean differs(String stated, OptionValue configured) {
        return !stated.isEmpty() && !stated.equals(configured.value());
    }

    private static String shown(OptionValue value) {
        return Text.name(value.value()) + " (" + value.place() + ")";
    }

    // While the SBOMs are sent

    /** Written before the call, so that the log of a stopped job shows which SBOM PIA may have. */
    static String sending(int number, int all, SelectedSbom sbom) {
        return "Sending SBOM " + number + " of " + all + ": " + sbom.product();
    }

    static List<String> accepted(SelectedSbom sbom, Outcome outcome) {
        String request = outcome.requestId().isEmpty() ? "" : " (request " + outcome.requestId() + ")";
        return List.of(
                "Accepted by PIA: " + sbom.product() + request + ". It is not processed yet.",
                "  Address for following the processing: " + outcome.followUpAddress() + " (not contacted)");
    }

    /** What has become of each SBOM. After a failure, it also says what a new run repeats. */
    static List<String> summary(List<SelectedSbom> sboms, boolean failed) {
        List<String> lines = new ArrayList<>();
        lines.add("Result of each selected SBOM:");
        for (SelectedSbom sbom : sboms) {
            String product = sbom.isRead() ? ", " + sbom.product() : "";
            String reason = sbom.state() == State.LEFT_OUT ? " (" + sbom.reason() + ")" : "";
            lines.add("  " + sbom.shownFile() + product + ": " + sbom.state() + reason);
        }
        if (failed && !with(State.ACCEPTED, sboms).isEmpty()) {
            lines.add("A new run sends the accepted SBOMs again.");
        }
        return lines;
    }

    static List<String> noToken(String step, SelectedSbom sbom, TokenFailure failure, List<SelectedSbom> sboms) {
        List<String> facts = new ArrayList<>(failure.explanation());
        facts.add(0, "This SBOM was not sent to PIA.");
        return failed(step, sbom, facts, sboms);
    }

    /** Every fact that is known about a call. None of several possible causes is presented as the right one. */
    static List<String> notAccepted(
            String step, SelectedSbom sbom, Outcome outcome, ConnectionSettings settings, List<SelectedSbom> sboms) {
        List<String> facts = new ArrayList<>();
        boolean answered = outcome.failure().isEmpty();
        facts.add("Category: " + outcome.category() + ". "
                + (answered
                        ? "The server answered with the status " + outcome.status()
                        : "There is no complete answer: " + outcome.failure())
                + ".");
        if (answered) {
            answer(outcome, facts);
        } else {
            connection(outcome, facts);
        }
        if (outcome.category() == Outcome.Category.AUTHENTICATION_OR_AUTHORIZATION) {
            facts.add("Possible causes:");
            facts.add("  - the token is invalid or has expired;");
            facts.add("  - the installation does not expect the audience " + unexpectedAudience(settings) + ";");
            facts.add("  - it does not accept the platform, the instance, the repository, the project or the event;");
            facts.add("  - PIA cannot reach the token service;");
            facts.add("  - no product is registered under exactly the name "
                    + Text.name(sbom.productName().value()) + ";");
            facts.add("  - the service behind PIA has refused the SBOM.");
        }
        if (outcome.versionPossible()) {
            facts.add("The service behind PIA may have refused the SBOM (CycloneDX "
                    + Text.name(sbom.checked().specVersion())
                    + "). In this case, it may have created the version all the same, without an SBOM and marked as the"
                    + " latest one. Publishing again does not remove this mark.");
        }
        if (outcome.result() == Outcome.Result.UNKNOWN) {
            facts.add(MAY_HAVE_BEEN_STORED);
        }
        facts.add(
                outcome.serverMayHaveToken()
                        ? received(settings.endpoint().value())
                        : "No server has received the token.");
        facts.add("What to do next: " + correction(outcome));
        return failed(step, sbom, facts, sboms);
    }

    private static String unexpectedAudience(ConnectionSettings settings) {
        return settings.audienceFromAddress()
                ? Text.name(settings.audience().value())
                        + ". It is the host of the address, because no audience is set."
                        + " If PIA expects another one, set <audience> or PIA_AUDIENCE"
                : "of the token";
    }

    private static void answer(Outcome outcome, List<String> facts) {
        String otherServer = "may come from another server, such as a proxy.";
        if (outcome.requestId().isEmpty()) {
            facts.add("The answer has no request ID, so it " + otherServer);
        } else {
            facts.add("Request: " + outcome.requestId() + "."
                    + (outcome.requestIdOfPia() ? "" : " PIA uses another form, so the answer " + otherServer));
        }
        if (!outcome.explanation().isEmpty()) {
            facts.add("Explanation of the server: " + outcome.explanation());
        }
        if (outcome.category() == Outcome.Category.REDIRECT) {
            facts.add(
                    outcome.location().isEmpty()
                            ? "The server redirects, but it names no address."
                            : "The server redirects to " + outcome.location() + ". The plugin has not followed it.");
        }
    }

    private static void connection(Outcome outcome, List<String> facts) {
        if (outcome.notVerified()) {
            facts.add("Possible causes:");
            facts.add("  - the address is wrong, or another server answers in the place of PIA;");
            facts.add("  - the certificate has expired or is for another host;");
            facts.add(
                    "  - this Java installation does not know the authority that has issued the certificate, or cannot"
                            + " read its trust store.");
        }
        if (outcome.proxyRefusal().isPresent()) {
            facts.add("The proxy " + outcome.proxy() + " has answered with the status " + outcome.status() + ".");
            facts.add(outcome.proxyRefusal().get().explanation());
            return;
        }
        if (outcome.result() == Outcome.Result.NOT_PUBLISHED && !outcome.notVerified()) {
            facts.add(
                    "The plugin has tried " + (outcome.attempts() == 1 ? "once" : outcome.attempts() + " times") + ".");
        }
        if (!outcome.proxy().isEmpty()) {
            facts.add("It has used the proxy " + outcome.proxy()
                    + (outcome.notVerified() ? "." : ", which may have refused the connection."));
        }
    }

    private static String correction(Outcome outcome) {
        if (outcome.result() == Outcome.Result.UNKNOWN) {
            return ask(outcome);
        }
        if (outcome.proxyRefusal().isPresent()) {
            return outcome.proxyRefusal().get().correction();
        }
        return switch (outcome.category()) {
            case AUTHENTICATION_OR_AUTHORIZATION ->
                "Check each cause, and ask the administrators of PIA"
                        + (hasShownId(outcome) ? " with the request ID" : "") + ".";
            case INVALID_REQUEST -> "Correct the value that the explanation names.";
            case REDIRECT -> "Check the option <endpoint>.";
            case REFUSAL ->
                "Read the explanation. The option <endpoint> may be wrong, the service behind PIA may not accept this"
                        + " version of CycloneDX, or a server in between may not accept the size.";
            default ->
                outcome.notVerified()
                        ? "First check the option <endpoint>. Add a certificate authority to the Java installation only"
                                + " if it belongs to your own organization or to the operator of this server, and get its"
                                + " certificate from them, never from this connection."
                        : "Check the address, the network and the proxy. Then start the job again.";
        };
    }

    /** Only PIA knows what has become of an SBOM with an unknown result. */
    private static String ask(Outcome outcome) {
        boolean fromAnotherServer = outcome.failure().isEmpty() && !outcome.requestIdOfPia();
        return (fromAnotherServer ? "First check the option <endpoint>. If it is right, ask" : "Ask")
                + " the administrators of PIA" + (hasShownId(outcome) ? ", with the request ID," : "") + WHETHER_STORED;
    }

    /** An ID that repeats the token is replaced by words without quotes. */
    private static boolean hasShownId(Outcome outcome) {
        return outcome.requestId().startsWith("\"");
    }

    private static String received(String endpoint) {
        return "The address " + endpoint
                + " has received the token or may have received it. The token stays valid until"
                + " it expires. If this is not the address of your PIA installation, tell the administrators of PIA. They"
                + " can see what was uploaded for the project.";
    }

    // After an error that nobody has foreseen

    static List<String> unforeseenBeforeTheFirstSbom(
            String step, Optional<SelectedSbom> beingChecked, List<SelectedSbom> sboms, Throwable error) {
        List<String> facts = new ArrayList<>();
        beingChecked.ifPresent(sbom ->
                facts.add("The plugin was reading or checking " + sbom.shownFile() + " (" + sbom.size() + " bytes)."));
        facts.add("No SBOM was sent, and no token was obtained.");
        return withSizes(Unexpected.message(step, facts, error), sboms, error);
    }

    /** If there is no current SBOM, PIA has accepted all of them. */
    static List<String> unforeseen(
            String step,
            Optional<SelectedSbom> current,
            Optional<Outcome> outcome,
            String endpoint,
            List<SelectedSbom> sboms,
            Throwable error) {
        List<String> facts = new ArrayList<>();
        if (current.isEmpty()) {
            facts.add("PIA has accepted every SBOM that was to be sent.");
        } else {
            State state = current.get().state();
            facts.add(line(current.get()));
            if (state == State.UNKNOWN) {
                facts.add(MAY_HAVE_BEEN_STORED + " Ask the administrators of PIA" + WHETHER_STORED);
            }
            if (state == State.UNKNOWN
                    || state == State.NOT_PUBLISHED
                            && outcome.filter(Outcome::serverMayHaveToken).isPresent()) {
                facts.add(received(endpoint));
            }
        }
        List<String> lines = new ArrayList<>(withSizes(Unexpected.message(step, facts, error), sboms, error));
        lines.addAll(summary(sboms, true));
        return lines;
    }

    /** The plugin keeps every SBOM in memory until it is sent, so that PIA gets exactly what was checked. */
    private static List<String> withSizes(List<String> lines, List<SelectedSbom> sboms, Throwable error) {
        if (!(error instanceof OutOfMemoryError)) {
            return lines;
        }
        long bytes = sboms.stream()
                .filter(SelectedSbom::isRead)
                .mapToLong(SelectedSbom::size)
                .sum();
        List<String> more = new ArrayList<>(lines);
        more.add("The SBOMs that the plugin has read so far have " + bytes + " bytes.");
        return more;
    }

    private static String line(SelectedSbom sbom) {
        return "SBOM: " + sbom.shownFile() + " (" + sbom.size() + " bytes), " + sbom.product() + ". Result: "
                + sbom.state() + ".";
    }

    private static List<String> failed(String step, SelectedSbom sbom, List<String> facts, List<SelectedSbom> sboms) {
        return Stream.of(List.of("Step \"" + step + "\" failed.", line(sbom)), facts, summary(sboms, true))
                .flatMap(List::stream)
                .toList();
    }
}
