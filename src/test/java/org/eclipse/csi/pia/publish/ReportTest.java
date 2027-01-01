package org.eclipse.csi.pia.publish;

import static org.eclipse.csi.pia.publish.Values.entry;
import static org.eclipse.csi.pia.publish.Values.own;
import static org.eclipse.csi.pia.publish.Values.value;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import org.eclipse.csi.pia.mock.MockAnswer;
import org.eclipse.csi.pia.mock.Tokens;
import org.eclipse.csi.pia.publish.OptionValue.Origin;
import org.eclipse.csi.pia.publish.ProjectSettings.Position;
import org.eclipse.csi.pia.publish.Publication.State;
import org.eclipse.csi.pia.publish.Values.Settings;
import org.eclipse.csi.pia.samples.Sample;
import org.junit.jupiter.api.Test;

/** The facts of messages.md, from the overview to the result, in complete publications to the mock. */
class ReportTest extends CompletePublication {
    // Overview

    @Test
    void showsEverythingBeforeTheFirstToken() throws Exception {
        Path file = sbom("target/bom.json", "my-product", "1.1.0");

        publish(project()
                .connection(
                        endpoint,
                        own("allowHttpOnLoopback", "true"),
                        value("audience", Values.AUDIENCE, Origin.ENVIRONMENT)));

        assertEquals(State.DONE, publication.state());
        String sha256 = java.util.HexFormat.of()
                .formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(file)));
        List<String> before =
                lines.subList(0, lines.indexOf("INFO Sending SBOM 1 of 1: \"my-product\" \"1.1.0\"")).stream()
                        .filter(line -> !line.startsWith("DEBUG "))
                        .toList();
        assertEquals(
                List.of(
                        "INFO Publishing 1 SBOM to PIA",
                        "INFO   Address:  " + endpoint.value() + " (POM org.example:my-product, line 7)",
                        "INFO   Audience: \"pia.example.org\" (environment variable PIA_AUDIENCE)",
                        "WARNING The audience \"pia.example.org\" names another host than the address "
                                + endpoint.value()
                                + ". Check that both belong to the same installation of PIA.",
                        "INFO   Token:    read from the environment variable PIA_ID_TOKEN",
                        "INFO   1. \"target/bom.json\"",
                        "INFO      SHA-256 " + sha256 + ", " + Files.size(file) + " bytes, CycloneDX \"1.6\"",
                        "INFO      Product \"my-product\" (artifactId of org.example:my-product)",
                        "INFO      Version \"1.1.0\" (version of org.example:my-product)",
                        "INFO      Asks PIA to mark it as the latest version"),
                before);
    }

    @Test
    void doesNotWarnIfTheAudienceNamesTheSameHost() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        environment.put("PIA_ID_TOKEN", Tokens.token("http://127.0.0.1"));

        assertTrue(failureOrNothing(project()
                        .connection(endpoint, own("allowHttpOnLoopback", "true"), own("audience", "http://127.0.0.1")))
                .contains("send the SBOM to PIA"));
        assertEquals(0, count("WARNING"));
    }

    /** FR-006. Without an audience of its own, the address decides, and the overview says so. */
    @Test
    void namesTheAddressAsTheOriginOfTheAudience() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        environment.put("PIA_ID_TOKEN", Tokens.token("127.0.0.1"));
        pia.answerUploads(MockAnswer.of(401, "{\"detail\": \"Invalid audience\"}"));

        String message = failure(project()
                .connection(endpoint, own("allowHttpOnLoopback", "true"), value("audience", "", Origin.DEFAULT)));

        assertEquals(1, count("INFO   Audience: \"127.0.0.1\" (host of the endpoint)"));
        assertEquals(0, count("WARNING"));
        assertTrue(
                message.contains("the installation does not expect the audience \"127.0.0.1\". It is the host of the"
                        + " address, because no audience is set. If PIA expects another one, set <audience> or"
                        + " PIA_AUDIENCE;"),
                message);
    }

    /** A token for another installation stays in the job. */
    @Test
    void sendsNoTokenForAnotherAudienceThanThatOfTheAddress() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");

        String message = failure(project()
                .connection(endpoint, own("allowHttpOnLoopback", "true"), value("audience", "", Origin.DEFAULT)));

        assertTrue(message.contains("the token names another audience"), message);
        assertTrue(message.contains("set the option <audience> to the one that PIA expects"), message);
        assertEquals(0, pia.begunUploads());
    }

    /** FR-010. The line comes before a failure too, because it can be the reason. It never repeats the value. */
    @Test
    void namesThePlaceOfAnIgnoredNameBeforeEverythingElse() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        String line = "INFO The product name from POM org.example:parent, line 9 is ignored. No project inherits it, so"
                + " only the project's own POM or the command line can set it.";

        publish(project().with(value("productName", TOKEN, Origin.INHERITED)));
        assertEquals(line, usual(0));
        shows("INFO Publishing 1 SBOM to PIA", "Product \"my-product\"");

        sbom("target/bom.json", "Whole Product", "1.1.0");
        String message = failure(project().with(value("productName", "Whole Product", Origin.INHERITED)));
        assertEquals(line, usual(0));
        assertTrue(message.contains("the SBOM states the name \"Whole Product\""), message);

        sbom("target/bom.json", "my-product", "1.1.0");
        publish(project().with(value("productVersion", "1", Origin.INHERITED)));
        assertEquals(line.replace("name", "version"), usual(0));
    }

    private String usual(int number) {
        return lines.stream()
                .filter(line -> !line.startsWith("DEBUG "))
                .toList()
                .get(number);
    }

    /** FR-014: the first line of a build that does not contain everything says what is missing. */
    @Test
    void saysWhatALimitedBuildCannotPublish() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        publish(project());
        assertEquals(0, count("This build leaves out") + count("does not count"));

        otherRoot = Optional.of("this build leaves out org.example:root");
        leftOutModules = List.of("org.example:api", "org.example:server");
        publish(project());

        assertEquals(
                List.of(
                        "INFO The list of the root project does not count, because this build leaves out"
                                + " org.example:root. Only what a module selects in its own POM counts.",
                        "WARNING This build leaves out modules: org.example:api, org.example:server. An SBOM of the"
                                + " whole product may be incomplete.",
                        "INFO Publishing 1 SBOM to PIA"),
                lines.stream()
                        .filter(line -> !line.startsWith("DEBUG "))
                        .limit(3)
                        .toList());
    }

    private String failureOrNothing(Settings project) {
        try {
            publish(project);
            return "";
        } catch (PublicationFailure e) {
            return e.getMessage();
        }
    }

    /** FC-38 and FC-40: the flag is only a request. */
    @Test
    void showsTheLatestFlagAsARequest() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");

        publish(project().with(own("latest", "false")));

        shows("INFO      Asks PIA not to mark it as the latest version");
        assertEquals(false, pia.uploads().get(0).fields().get("is_latest"));
    }

    @Test
    void showsBothVersionsWithAWarning() throws Exception {
        sbom("target/bom.json", "my-product", "1.0.0");

        publish(project().with(own("productVersion", "1.1.0")));

        shows("WARNING \"target/bom.json\": the SBOM states the version \"1.0.0\", but the configured one is"
                + " \"1.1.0\".");
        assertEquals(2, count("WARNING")); // The other one is about the audience.
    }

    /** SEC-022b. */
    @Test
    void showsBothNamesAndWarnsOnlyIfTheProjectHasAnotherOneToo() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        publish(project().with(own("productName", "registered")));
        shows("INFO      \"target/bom.json\": the SBOM states the name \"my-product\", and the configured one is"
                + " \"registered\".");
        assertEquals(1, count("WARNING"));

        sbom("target/bom.json", "other", "1.1.0");
        publish(project().with(own("productName", "registered")));
        shows("WARNING \"target/bom.json\": the SBOM states the name \"other\", and the configured one is"
                + " \"registered\". The project org.example:my-product has another artifactId too");
    }

    @Test
    void saysNothingAboutAValueThatTheSbomDoesNotState() throws Exception {
        sbom("target/bom.json", null, null);

        publish(project().with(own("productName", "a")).with(own("productVersion", "1")));

        assertEquals(0, count("the SBOM states"));
    }

    @Test
    void showsWhatIsLeftOutWithAllFacts() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0-SNAPSHOT");

        publish(project().version("1.1.0-SNAPSHOT").with(own("skipSnapshots", "true")));

        assertEquals(State.SHOWN, publication.state());
        shows(
                "Publishing 0 SBOMs to PIA",
                "  Left out (skipSnapshots): \"target/bom.json\"",
                "SHA-256 ",
                "Version \"1.1.0-SNAPSHOT\"",
                "Nothing was sent, because every selected SBOM is left out.");
        assertEquals(0, pia.begunUploads());
    }

    @Test
    void showsAWarningAboutANameOnce() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        Problem warning = new Problem("Property pia.skpi", "POM a:b, line 3", "nobody knows it", "Correct it.");
        warnings.addAll(List.of(warning, warning));

        publish(project());

        assertEquals(1, count("WARNING Property pia.skpi (POM a:b, line 3): nobody knows it. Correct it."));
    }

    /** The unknown name can be the reason for the problem. */
    @Test
    void showsAWarningAlsoBeforeAFailure() {
        warnings.add(new Problem("Property pia.skpi", "", "nobody knows it", "Correct it."));

        failure(project());

        assertEquals(1, count("pia.skpi"));
    }

    // Local checks

    @Test
    void namesAllProblemsInOneMessage() {
        offline = true;
        Settings project = project()
                .connection(
                        value("endpoint", "", Origin.DEFAULT),
                        value("audience", "", Origin.DEFAULT),
                        own("connectTimeoutSeconds", "0"))
                .with(own("latest", "maybe"));

        String message = failure(project);

        assertEquals(State.REFUSED, publication.state());
        assertEquals("No SBOM was sent. The plugin found 5 problems before it obtained a token:", first(message));
        for (String part : List.of(
                "Option endpoint: ",
                "connectTimeoutSeconds",
                "latest",
                "\"target/bom.json\" (default",
                "Maven: it works offline")) {
            assertTrue(message.contains(part), message);
        }
        assertEquals(0, count("INFO"));
    }

    private static String first(String message) {
        return message.lines().findFirst().orElseThrow();
    }

    @Test
    void refusesToWorkOfflineUnlessThereIsNothingToSend() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0-SNAPSHOT");
        offline = true;
        Settings project = project().version("1.1.0-SNAPSHOT");

        String message = failure(project);
        assertTrue(message.contains("Maven: it works offline"), message);
        assertTrue(message.contains("A dry run works offline."), message);

        publish(project.with(own("dryRun", "true")));
        publish(project.with(own("dryRun", "false")).with(own("skipSnapshots", "true")));
        assertEquals(State.SHOWN, publication.state());
    }

    /** 001, FR-008. A dry run finds it as well. */
    @Test
    void refusesATraceThatWouldPrintTheToken() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        String property = "jdk.httpclient.HttpClient.log";
        System.setProperty(property, "headers");
        try {
            for (String dryRun : List.of("true", "false")) {
                String message = failure(project().with(own("dryRun", dryRun)));
                assertTrue(message.contains("Java property " + property), message);
            }
        } finally {
            System.clearProperty(property);
        }
        assertEquals(0, pia.begunUploads());
    }

    @Test
    void refusesDifferentConnectionsInOneBuild() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        OptionValue other = value("endpoint", "https://other.example.org", Origin.INHERITED);

        String message = failure(project(), project().connection(other, own("allowHttpOnLoopback", "true")));

        assertTrue(message.contains("Option endpoint: this build has different values for it"), message);
        assertTrue(message.contains("org.example:my-product (POM org.example:my-product, line 7)"), message);
        assertTrue(message.contains("org.example:my-product (POM org.example:parent, line 9)"), message);
        assertFalse(message.contains("other.example.org"), message);
        assertEquals(0, pia.begunUploads());
    }

    // Sending

    @Test
    void sendsOneSbomAfterTheOther() throws Exception {
        sbom("a.json", "a", "1.1.0");
        sbom("b.json", "b", "1.1.0");

        publish(project()
                .entries(
                        entry(1, own("file", "a.json"), own("productName", "a")),
                        entry(2, own("file", "b.json"), own("productName", "b"))));

        List<String> sent = lines.stream()
                .filter(line -> line.matches("INFO (Sending|Accepted|  Address for|Result|  \"[ab]).*"))
                .toList();
        assertEquals("INFO Sending SBOM 1 of 2: \"a\" \"1.1.0\"", sent.get(0));
        assertTrue(
                sent.get(1)
                        .matches("INFO Accepted by PIA: \"a\" \"1.1.0\" \\(request \"[0-9a-f]{16}\"\\)\\. It is not"
                                + " processed yet\\."),
                sent.get(1));
        assertTrue(
                sent.get(2).matches("INFO   Address for following the processing: \"http.+\" \\(not contacted\\)"),
                sent.get(2));
        assertEquals("INFO Sending SBOM 2 of 2: \"b\" \"1.1.0\"", sent.get(3));
        assertEquals(
                List.of(
                        "INFO Result of each selected SBOM:",
                        "INFO   \"a.json\", \"a\" \"1.1.0\": accepted",
                        "INFO   \"b.json\", \"b\" \"1.1.0\": accepted"),
                sent.subList(6, 9));
        assertEquals(2, pia.uploads().size());
        assertEquals(0, count(TOKEN));
    }

    @Test
    void sendsExactlyTheBytesOfTheFile() throws Exception {
        Path file = folder.resolve("target/bom.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "\uFEFF" + Sample.sbomText("my-product", "1.1.0", "1.4") + " \r\n");

        publish(project());

        Map<String, Object> fields = pia.uploads().get(0).fields();
        assertEquals("my-product", fields.get("product_name"));
        assertEquals("1.1.0", fields.get("product_version"));
        assertEquals(
                java.util.Base64.getEncoder().encodeToString(Files.readAllBytes(file)),
                String.valueOf(fields.get("bom")));
    }

    @Test
    void stopsAtTheFirstSbomThatIsNotAccepted() throws Exception {
        for (String name : List.of("a", "b", "c")) {
            sbom(name + ".json", name, "1.1.0");
        }
        sbom("s.json", "s", "1-SNAPSHOT");
        pia.answerUploads(
                MockAnswer.of(200, "{\"polling_url\": \"https://sbom.example.org/x\"}"), MockAnswer.of(500, "{}"));
        Settings project = project().with(own("skipSnapshots", "true"));
        project.entries(Stream.of("a", "b", "c", "s")
                .map(name -> entry(
                        name.charAt(0),
                        own("file", name + ".json"),
                        own("productName", name),
                        own("productVersion", name.equals("s") ? "1-SNAPSHOT" : "1.1.0")))
                .toArray(SbomEntry[]::new));

        String message = failure(project);

        assertEquals(State.STOPPED, publication.state());
        assertEquals(2, pia.begunUploads());
        assertEquals("Step \"send the SBOM to PIA\" failed.", first(message));
        for (String part : List.of(
                "SBOM: \"b.json\" (" + Files.size(folder.resolve("b.json"))
                        + " bytes), \"b\" \"1.1.0\". Result: unknown.",
                "Category: server error. The server answered with the status 500.",
                "The SBOM may have been stored.",
                "  \"a.json\", \"a\" \"1.1.0\": accepted",
                "  \"b.json\", \"b\" \"1.1.0\": unknown",
                "  \"c.json\", \"c\" \"1.1.0\": not attempted",
                "  \"s.json\", \"s\" \"1-SNAPSHOT\": left out (skipSnapshots)",
                "A new run sends the accepted SBOMs again.")) {
            assertTrue(message.contains(part), () -> part + " is missing in " + message);
        }
    }

    @Test
    void saysThatARefusedSbomIsNotPublished() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        pia.answerUploads(MockAnswer.of(422, "{\"detail\": \"No such product\"}"));

        String message = failure(project());

        assertTrue(message.contains("Result: not published."), message);
        assertTrue(message.contains("Category: invalid request."), message);
        assertTrue(message.contains("No such product"), message);
        assertFalse(message.contains("may have been stored"), message);
        assertFalse(message.contains("A new run"), message);
    }

    @Test
    void sendsNothingWithoutAToken() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        environment.clear();

        String message = failure(project());

        assertEquals(State.STOPPED, publication.state());
        assertEquals("Step \"obtain a token\" failed.", first(message));
        for (String part : List.of(
                "This SBOM was not sent to PIA.",
                "The environment variable PIA_ID_TOKEN: it is missing or empty, and the CI platform offers no request",
                "What to do next: Give the job the right to request a token")) {
            assertTrue(message.contains(part), () -> part + " is missing in " + message);
        }
        assertTrue(message.contains("\"target/bom.json\", \"my-product\" \"1.1.0\": not published"), message);
        assertEquals(0, pia.begunUploads());
        assertEquals(0, count("Sending"));
    }

    /** FR-027. No cause is presented as certain. */
    @Test
    void listsAllCausesOfA401() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        pia.answerUploads(MockAnswer.of(401, "{\"detail\": \"Not authenticated\"}"));

        String message = failure(project());

        for (String part : List.of(
                "Possible causes:",
                "the token is invalid or has expired",
                "does not expect the audience of the token;",
                "does not accept the platform, the instance, the repository, the project or the event",
                "PIA cannot reach the token service",
                "no product is registered under exactly the name \"my-product\"",
                "the service behind PIA has refused the SBOM",
                "What to do next: Check each cause, and ask the administrators of PIA with the request ID.")) {
            assertTrue(message.contains(part), () -> part + " is missing in " + message);
        }
        assertEquals(1, pia.begunUploads());
    }

    @Test
    void listsThemForNoOtherStatus() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        pia.answerUploads(MockAnswer.of(422, "{\"detail\": \"Not valid\"}"));

        String message = failure(project());

        assertTrue(message.contains("422"), message);
        assertFalse(message.contains("Possible causes"), message);
    }

    /** messages.md, rule 1. */
    @Test
    void writesStepsAndSizesForSomebodyWhoLooksForAMistake() throws Exception {
        Path file = sbom("target/bom.json", "my-product", "1.1.0");

        publish(project());

        assertEquals(
                List.of(
                        "DEBUG Step: check the configuration and the SBOMs. Executions of the goal: 1",
                        "DEBUG Step: obtain a token for SBOM 1 of 1",
                        "DEBUG Step: send " + Files.size(file) + " bytes to PIA",
                        "DEBUG Status 200 after 1 attempt"),
                lines.stream().filter(line -> line.startsWith("DEBUG")).toList());
    }

    @Test
    void namesTheWayOfTheTokenAndAnUnusedOne() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        environment.put("ACTIONS_ID_TOKEN_REQUEST_URL", endpoint.value() + "/token");
        environment.put("ACTIONS_ID_TOKEN_REQUEST_TOKEN", "credential");
        String unused = "The environment variable PIA_ID_TOKEN is not used, because the plugin requests the token.";

        publish(project());
        shows("INFO   Token:    requested from the CI platform, a new one for each SBOM");
        assertEquals(1, count(unused));

        publish(project().with(own("dryRun", "true")));
        shows("INFO   Token:    requested from the CI platform");
        assertEquals(0, count(unused));

        environment.remove("PIA_ID_TOKEN");
        publish(project());
        assertEquals(0, count(unused));

        environment.put("MY_TOKEN", TOKEN);
        publish(project().connection(endpoint, own("allowHttpOnLoopback", "true"), own("tokenSource", "env:MY_TOKEN")));
        shows("INFO   Token:    read from the environment variable MY_TOKEN");
    }

    @Test
    void makesADryRunWithoutATokenOrACall() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        environment.clear();

        publish(project().with(own("dryRun", "true")));

        assertEquals(State.SHOWN, publication.state());
        shows("Dry run: this would publish 1 SBOM to PIA");
        assertEquals(
                List.of(
                        "INFO Dry run: nothing was sent, and no token was obtained.",
                        "INFO Not checked: whether PIA accepts the identity, whether the products are registered,",
                        "INFO and whether PIA can be reached."),
                lines.subList(lines.size() - 3, lines.size()));
        assertEquals(0, count("Publishing"));
        assertEquals(0, pia.begunUploads());
    }

    /** data-model.md, "Publication": one project is enough, unless it is skipped. */
    @Test
    void makesADryRunIfAnyProjectAsksForIt() throws Exception {
        sbom("target/bom.json", "my-product", "1.1.0");
        Settings asking = new Settings(folder.resolve("api"))
                .named("api")
                .position(Position.MODULE)
                .connection(endpoint, own("allowHttpOnLoopback", "true"))
                .with(own("dryRun", "true"));

        publish(project(), asking);
        assertEquals(State.SHOWN, publication.state());
        assertEquals(0, pia.begunUploads());

        publish(project(), asking.with(own("skip", "true")));
        assertEquals(State.DONE, publication.state());
    }

    /** One token for each SBOM, and none is kept (001, FR-004). */
    @Test
    void obtainsATokenForEachSbom() throws Exception {
        sbom("a.json", "a", "1.1.0");
        sbom("b.json", "b", "1.1.0");
        environment.clear();
        environment.put("ACTIONS_ID_TOKEN_REQUEST_URL", endpoint.value() + "/token?x=1");
        environment.put("ACTIONS_ID_TOKEN_REQUEST_TOKEN", "credential");

        publish(project()
                .entries(
                        entry(1, own("file", "a.json"), own("productName", "a")),
                        entry(2, own("file", "b.json"), own("productName", "b"))));

        assertEquals(2, pia.tokenRequests().size());
        assertEquals(2, pia.uploads().size());
    }
}
