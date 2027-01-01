package org.eclipse.csi.pia.publish;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.eclipse.csi.pia.identity.IdentityToken;
import org.eclipse.csi.pia.identity.TokenFailure;
import org.eclipse.csi.pia.identity.TokenSource;
import org.eclipse.csi.pia.service.Outcome;
import org.eclipse.csi.pia.service.PiaClient;

/** The one publication of a Maven run. It begins after the last project, in one thread. */
public final class Publication {
    /** How far the publication has come. */
    public enum State {
        /** Maven still builds, and the executions of the goal hand over their settings. */
        COLLECTING,
        /** No project publishes or makes a dry run. */
        NOTHING_TO_DO,
        /** Something is wrong. Nothing was sent, and no token was obtained. */
        REFUSED,
        /** A project has failed or was not built, so nothing is even checked. */
        BUILD_FAILED,
        /** The plugin checks the configuration and the SBOMs. */
        CHECKING,
        /** The overview was all, because this is a dry run or every SBOM is left out. */
        SHOWN,
        /** The plugin obtains tokens and sends the SBOMs, one after the other. */
        SENDING,
        /** PIA has accepted every SBOM. */
        DONE,
        /** PIA has not accepted an SBOM, so the plugin has not sent the next ones. */
        STOPPED
    }

    /** The line for a build that would have published. */
    private static final String BUILD_HAS_FAILED =
            "No SBOM is published, because a project of this build has failed or was not built.";

    /** Kept for the message after a lack of memory. */
    private static final int RESERVE = 1024 * 1024;

    private final Build build;
    private final List<ProjectSettings> executions;
    private final Console console;
    private final AtomicReference<byte[]> reserve = new AtomicReference<>(new byte[RESERVE]);
    private State state = State.COLLECTING;

    // What a message needs after an error that nobody has foreseen.
    private String step = "check the configuration and the SBOMs";
    private Optional<Selection> selection = Optional.empty();
    private String endpoint = "";
    private Optional<SelectedSbom> current = Optional.empty();
    private Optional<Outcome> outcome = Optional.empty();

    /**
     * Prepares a publication.
     *
     * @param build what Maven knows about this run
     * @param console where the plugin writes
     */
    public Publication(Build build, Console console) {
        this.build = build;
        this.executions = ProjectSettings.together(build.executions());
        this.console = console;
    }

    /**
     * Refuses a build that uses several versions of the plugin. This comes before everything else, because another
     * version can hand over its settings in another form.
     *
     * @param projects the versions, each with the projects that use it
     * @return the failure for this build
     */
    public static PublicationFailure severalVersions(Map<String, Set<String>> projects) {
        String versions = projects.entrySet().stream()
                .map(each -> each.getKey() + " in " + String.join(", ", each.getValue()))
                .collect(Collectors.joining("; "));
        return new PublicationFailure(Report.refused(List.of(new Problem(
                "Plugin",
                "",
                "this build uses several versions of it: " + versions,
                "Use the same version in all projects."))));
    }

    /**
     * Says that nothing is published, because a project has failed.
     *
     * @param console where the plugin writes
     */
    public static void buildHasFailed(Console console) {
        console.info(BUILD_HAS_FAILED);
    }

    /**
     * Tells how far the publication has come.
     *
     * @return the state
     */
    public State state() {
        return state;
    }

    /**
     * Publishes, if there is something to publish. Every error ends as a failure with words of the plugin.
     *
     * @param allSucceeded whether every project of the build has succeeded
     * @throws PublicationFailure if the build has to fail
     */
    public void run(boolean allSucceeded) throws PublicationFailure {
        try {
            decide(allSucceeded);
        } catch (PublicationFailure e) {
            state = stateAfterAFailure();
            throw e;
        } catch (Throwable e) {
            reserve.set(null);
            throw new PublicationFailure(unforeseen(e));
        }
    }

    /** Says what is certain about each SBOM after an error that nobody has foreseen. */
    private List<String> unforeseen(Throwable error) {
        List<SelectedSbom> sboms = selection.map(Selection::sboms).orElse(List.of());
        sboms.forEach(SelectedSbom::forgetContent);
        boolean sending = state == State.SENDING;
        state = stateAfterAFailure();
        if (!sending) {
            return Report.unforeseenBeforeTheFirstSbom(step, selection.flatMap(Selection::beingChecked), sboms, error);
        }
        current.ifPresent(sbom -> stopAt(sbom, stateAfterAnError(sbom), sboms));
        return Report.unforeseen(step, current, outcome, endpoint, sboms, error);
    }

    /** An answer of PIA decides, also if nobody could read about it. */
    private SelectedSbom.State stateAfterAnError(SelectedSbom sbom) {
        return switch (sbom.state()) {
            case READY -> SelectedSbom.State.NOT_PUBLISHED;
            case BEING_SENT -> outcome.map(Publication::stateAfter).orElse(SelectedSbom.State.UNKNOWN);
            default -> sbom.state();
        };
    }

    private static SelectedSbom.State stateAfter(Outcome outcome) {
        return switch (outcome.result()) {
            case ACCEPTED -> SelectedSbom.State.ACCEPTED;
            case NOT_PUBLISHED -> SelectedSbom.State.NOT_PUBLISHED;
            case UNKNOWN -> SelectedSbom.State.UNKNOWN;
        };
    }

    private State stateAfterAFailure() {
        return state == State.SENDING ? State.STOPPED : State.REFUSED;
    }

    private void decide(boolean allSucceeded) throws PublicationFailure {
        List<ProjectSettings> takingPart = ProjectSettings.takingPart(executions);
        if (!allSucceeded) {
            state = takingPart.isEmpty() ? State.NOTHING_TO_DO : State.BUILD_FAILED;
            if (!takingPart.isEmpty()) {
                buildHasFailed(console);
            }
        } else if (!takingPart.isEmpty()) {
            state = State.CHECKING;
            publish(takingPart);
        } else if (calledWithoutConfiguration()) {
            throw new PublicationFailure(Report.refused(List.of(new Problem(
                    "Plugin",
                    "",
                    "the goal was called directly, but no POM of this build configures the plugin",
                    "Add org.eclipse.csi:pia-maven-plugin with its version, <endpoint> and <audience> to <plugins> or"
                            + " <pluginManagement> of the project or of a parent POM."))));
        } else {
            state = State.NOTHING_TO_DO;
        }
    }

    /** Story 3, scenario 4. A project that names the plugin but is skipped shows that the build knows it. */
    private boolean calledWithoutConfiguration() {
        return executions.stream()
                        .anyMatch(each -> each.directCall() && !each.skip().isOn())
                && executions.stream().noneMatch(ProjectSettings::named);
    }

    private void publish(List<ProjectSettings> takingPart) throws PublicationFailure {
        console.debug("Step: " + step + ". Executions of the goal: " + executions.size());
        Report.warnings(build.warnings(), console);
        Report.limits(build, console);
        boolean dryRun = checked().anyMatch(each -> each.dryRun().isOn());
        Selection selected = new Selection(build, takingPart);
        selection = Optional.of(selected);
        selected.run();
        Report.ignored(selected.ignored(), console);
        List<SelectedSbom> sboms = selected.sboms();
        List<SelectedSbom> ready = sboms.stream()
                .filter(sbom -> sbom.state() == SelectedSbom.State.READY)
                .toList();

        List<Problem> problems = new ArrayList<>();
        checked().forEach(each -> problems.addAll(each.allProblems()));
        build.projects().forEach(each -> problems.addAll(each.problems()));
        problems.addAll(selected.problems());
        List<ProjectSettings> connecting = selected.selecting().isEmpty() ? takingPart : selected.selecting();
        connecting.forEach(each -> each.connection().missing().forEach(problems::add));
        ConnectionSettings.differences(connecting).forEach(problems::add);
        for (String property : PiaClient.tracesWithTheToken()) {
            problems.add(new Problem(
                    "Java property " + property,
                    "",
                    "this network trace would print the token",
                    "Remove the property, or choose a value that prints no headers and no content."));
        }
        if (build.offline() && !dryRun && !ready.isEmpty()) {
            problems.add(new Problem(
                    "Maven",
                    "",
                    "it works offline, so nothing can be sent",
                    "Start it without --offline. A dry run works offline."));
        }
        if (!problems.isEmpty()) {
            throw new PublicationFailure(Report.refused(problems));
        }

        ConnectionSettings connection = connecting.get(0).connection();
        TokenSource source = build.connector().tokenSource(connection);
        Report.overview(connection, source, sboms, dryRun, console);
        if (dryRun || ready.isEmpty()) {
            Report.nothingSent(dryRun).forEach(console::info);
            state = State.SHOWN;
            return;
        }
        if (source.ignoresTheDefaultVariable()) {
            console.info("The environment variable " + TokenSource.DEFAULT_VARIABLE
                    + " is not used, because the plugin requests the token.");
        }
        send(ready, sboms, connection, source);
        step = "write the summary";
        Report.summary(sboms, false).forEach(console::info);
        state = State.DONE;
    }

    /** The projects whose configuration counts, also if they do not take part. */
    private Stream<ProjectSettings> checked() {
        return executions.stream().filter(each -> !each.skip().isOn());
    }

    /** Sends one SBOM after the other, each with a token of its own. The first one that is not accepted is the last. */
    private void send(
            List<SelectedSbom> ready, List<SelectedSbom> all, ConnectionSettings connection, TokenSource source)
            throws PublicationFailure {
        PiaClient client = build.connector().client(connection, source);
        endpoint = connection.endpoint().value();
        state = State.SENDING;
        int number = 0;
        for (SelectedSbom sbom : ready) {
            number++;
            outcome = Optional.empty();
            current = Optional.of(sbom);
            step = "obtain a token";
            console.debug("Step: " + step + " for SBOM " + number + " of " + ready.size());
            IdentityToken token;
            try {
                token = source.obtain(connection.audience().value());
            } catch (TokenFailure e) {
                stopAt(sbom, SelectedSbom.State.NOT_PUBLISHED, all);
                throw new PublicationFailure(Report.noToken(step, sbom, e, all));
            }
            step = "send the SBOM to PIA";
            sbom.state(SelectedSbom.State.BEING_SENT);
            console.info(Report.sending(number, ready.size(), sbom));
            console.debug("Step: send " + sbom.size() + " bytes to PIA");
            Outcome answer = client.send(token, sbom.upload());
            outcome = Optional.of(answer);
            console.debug("Status " + answer.status() + " after " + answer.attempts()
                    + (answer.attempts() == 1 ? " attempt" : " attempts"));
            sbom.forgetContent();
            if (answer.result() != Outcome.Result.ACCEPTED) {
                stopAt(sbom, stateAfter(answer), all);
                throw new PublicationFailure(Report.notAccepted(step, sbom, answer, endpoint, all));
            }
            sbom.state(SelectedSbom.State.ACCEPTED);
            Report.accepted(sbom, answer).forEach(console::info);
        }
        current = Optional.empty();
    }

    private static void stopAt(SelectedSbom sbom, SelectedSbom.State result, List<SelectedSbom> all) {
        sbom.state(result);
        all.stream()
                .filter(each -> each.state() == SelectedSbom.State.READY)
                .forEach(each -> each.state(SelectedSbom.State.NOT_ATTEMPTED));
    }
}
