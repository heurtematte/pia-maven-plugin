package org.eclipse.csi.pia.publish;

import java.math.BigInteger;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.eclipse.csi.pia.identity.AudienceHost;
import org.eclipse.csi.pia.identity.TokenSource;
import org.eclipse.csi.pia.publish.OptionValue.Origin;
import org.eclipse.csi.pia.service.PiaClient;
import org.eclipse.csi.pia.service.SbomUpload;
import org.eclipse.csi.pia.text.Text;

/**
 * What a project says about the connection to PIA.
 *
 * @param endpoint the base address of the installation
 * @param audience the audience that the installation expects. If nobody has set one, it is the host of the address
 * @param tokenSource how the token is obtained
 * @param connectTimeoutSeconds the time limit until a connection is ready
 * @param answerTimeoutSeconds the time limit for sending and for the answer
 * @param allowHttpOnLoopback whether a server on this machine may do without encryption
 */
public record ConnectionSettings(
        OptionValue endpoint,
        OptionValue audience,
        OptionValue tokenSource,
        OptionValue connectTimeoutSeconds,
        OptionValue answerTimeoutSeconds,
        OptionValue allowHttpOnLoopback) {
    /** More seconds than any build lasts. Java could not count with much more. */
    private static final BigInteger LONGEST = BigInteger.valueOf(Integer.MAX_VALUE);

    /** Takes the audience from the address if nobody has set one. An address with a problem supplies nothing. */
    public ConnectionSettings {
        if (audience.origin() == Origin.DEFAULT
                && canBeChecked(endpoint)
                && addressProblem(endpoint, allowHttpOnLoopback).isEmpty()) {
            audience = new OptionValue(
                    audience.name(),
                    AudienceHost.of(endpoint.value()),
                    Origin.DEFAULT,
                    "host of the endpoint",
                    OptionValue.Gap.NONE);
        }
    }

    /**
     * Gives the time limit until a connection is ready.
     *
     * @return the limit, if the settings have no problem
     */
    public Duration connectLimit() {
        return limit(connectTimeoutSeconds);
    }

    /**
     * Gives the time limit for sending and for the complete answer.
     *
     * @return the limit, if the settings have no problem
     */
    public Duration answerLimit() {
        return limit(answerTimeoutSeconds);
    }

    /** Whether nobody has set the audience, so that it is the host of the address. */
    boolean audienceFromAddress() {
        return audience.origin() == Origin.DEFAULT && !audience.value().isEmpty();
    }

    private static Duration limit(OptionValue seconds) {
        return Duration.ofSeconds(new BigInteger(seconds.value()).min(LONGEST).intValueExact());
    }

    /** The mistakes that count for every project in which the goal runs, also for one that is not enabled. */
    Stream<Problem> problems() {
        List<Problem> problems = new ArrayList<>();
        values().forEach(value -> value.problem().ifPresent(problems::add));
        if (!allowHttpOnLoopback.isOnOrOff()) {
            problems.add(allowHttpOnLoopback.neitherOnNorOff());
        }
        if (canBeChecked(endpoint)) {
            String problem = addressProblem(endpoint, allowHttpOnLoopback);
            if (!problem.isEmpty()) {
                problems.add(endpoint.wrong(
                        problem, "Set the base address of the installation, such as https://pia.example.org."));
            }
        }
        if (canBeChecked(tokenSource) && !TokenSource.isValid(tokenSource.value())) {
            problems.add(tokenSource.wrong(
                    "its value has none of the valid forms. It is not shown, because it could be a secret",
                    "Use request, env:NAME or file:PATH."));
        }
        Stream.of(connectTimeoutSeconds, answerTimeoutSeconds)
                .filter(ConnectionSettings::canBeChecked)
                .filter(limit -> !limit.value().matches("0*[1-9][0-9]*"))
                .map(limit -> limit.wrong(
                        "the value " + Text.name(limit.value()) + " is not valid",
                        "Use a whole number greater than 0."))
                .forEach(problems::add);
        return problems.stream();
    }

    /** A wrong switch is a problem of its own. It must not lead to a second one here. */
    private static String addressProblem(OptionValue endpoint, OptionValue allowHttpOnLoopback) {
        return PiaClient.endpointProblem(endpoint.value(), allowHttpOnLoopback.mayBeOn(), SbomUpload.PATH);
    }

    private Stream<OptionValue> values() {
        return Stream.of(endpoint, audience, tokenSource, connectTimeoutSeconds, answerTimeoutSeconds);
    }

    /** A value that is there and has no problem yet, whatever it is meant for. */
    private static boolean canBeChecked(OptionValue value) {
        return !value.value().isEmpty() && value.problem().isEmpty();
    }

    /** The address has no default. Only a project that selects an SBOM needs it. */
    Stream<Problem> missing() {
        return Stream.of(endpoint)
                .filter(value -> value.isComplete() && value.value().isEmpty())
                .map(value -> new Problem(
                        "Option endpoint",
                        "",
                        "it is not set",
                        "Set <endpoint> in the configuration of the plugin, or the environment variable PIA_ENDPOINT, for"
                                + " example to https://pia.example.org."));
    }

    /**
     * All SBOMs of a build go to one installation, so the projects that select one need the same settings. A value with
     * a problem of its own does not count, because it would only lead to a second message about the same mistake.
     */
    static Stream<Problem> differences(List<ProjectSettings> projects) {
        boolean oneAddress = projects.stream()
                        .map(each -> each.connection().endpoint().value())
                        .distinct()
                        .count()
                == 1;
        return Stream.<Function<ConnectionSettings, OptionValue>>of(
                        ConnectionSettings::endpoint,
                        ConnectionSettings::audience,
                        ConnectionSettings::tokenSource,
                        ConnectionSettings::connectTimeoutSeconds,
                        ConnectionSettings::answerTimeoutSeconds,
                        ConnectionSettings::allowHttpOnLoopback)
                .map(option -> projects.stream()
                        .map(each -> Map.entry(each.project(), option.apply(each.connection())))
                        .filter(each -> counts(each.getValue(), oneAddress))
                        .toList())
                .filter(option -> option.stream()
                                .map(each -> each.getValue().value())
                                .distinct()
                                .count()
                        > 1)
                .map(option -> new Problem(
                        "Option " + option.get(0).getValue().name(),
                        "",
                        "this build has different values for it: "
                                + option.stream()
                                        .map(each -> each.getKey() + " ("
                                                + each.getValue().place() + ")")
                                        .distinct()
                                        .collect(Collectors.joining(", ")),
                        "All SBOMs of a build go to one installation. Use the same value everywhere."));
    }

    /** An audience from the address differs with the address, or is missing with it. That is one mistake, not two. */
    private static boolean counts(OptionValue value, boolean oneAddress) {
        return value.problem().isEmpty()
                && (!value.name().equals("audience")
                        || value.origin() != Origin.DEFAULT
                        || oneAddress && !value.value().isEmpty());
    }
}
