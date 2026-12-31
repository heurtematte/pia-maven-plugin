package org.eclipse.csi.pia.samples;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;
import org.eclipse.csi.pia.mock.MockPia;
import org.eclipse.csi.pia.mock.MockProxy;

/**
 * The base of the class that belongs to each folder in {@code src/it/}: research.md, R25. The hooks of a sample call
 * {@link #before} and {@link #after} for each of its builds, with one line of Groovy.
 *
 * <p>After each build, this class refuses everything that the sample does not expect: an upload, a request for a token,
 * a request at the proxy, a connection to the forbidden port, another header or field, a control character or a command
 * in the output, and a secret anywhere.
 */
public abstract class Sample {
    private static final Set<String> TOKEN_REQUEST_HEADERS =
            Set.of("accept", "authorization", "content-length", "host", "user-agent");
    private static final Set<String> UPLOAD_HEADERS =
            Set.of("accept", "authorization", "content-length", "content-type", "host", "user-agent");
    private static final Set<String> UPLOAD_FIELDS = Set.of("product_name", "product_version", "is_latest", "bom");

    /** Text that a terminal or a CI platform would carry out instead of showing it. */
    private static final List<String> COMMANDS = List.of("\u001b", "::error", "::add-mask", "##[");

    private static final Pattern LEVEL = Pattern.compile("^\\[(DEBUG|INFO|WARNING|ERROR)\\].*");
    private static final Pattern TRACE = Pattern.compile("^(?:Caused by: )?[\\w.$]+(?:Exception|Error)(?::.*)?$");

    private final List<String> problems = new ArrayList<>();
    private Memory memory;
    private Path folder;
    private Path target;
    private Properties userProperties;
    private MockPia mock;
    private MockPia.Part part;
    private MockProxy.Host proxy;
    private String token;
    private String credential;
    private String output;
    private String messages;
    private int checks;
    private int sent;
    private int begun = -1;
    private int tokenRequests;
    private List<String> proxyRequests = List.of();

    /** What the builds of one sample have to remember, because each hook creates its own object. */
    private static final class Memory {
        private final Set<String> secrets = new HashSet<>();
        private final Map<Path, String> filesWithASecret = new HashMap<>();
        private final List<String[]> logins = new ArrayList<>();
        private int length;
        private int connections;
    }

    /** Creates files and replaces answers of the mock before this build. */
    protected void prepare(int build) throws IOException {}

    /** Says what this build has to show in its output and what the mock has to receive. */
    protected abstract void check(int build) throws IOException;

    /** The first part of the path in the address of PIA. The empty text stands for an address without a path. */
    protected String path(int build) {
        return folder.getFileName().toString();
    }

    /** Called by the hook {@code prebuild.N.groovy} with the variables of the Invoker Plugin. */
    public final boolean before(int build, Map<String, Object> variables) throws IOException {
        open(build, variables);
        part.reset();
        proxy.reset();
        Path log = folder.resolve("build.log");
        memory.length = Files.exists(log) ? Files.readAllBytes(log).length : 0;
        memory.connections = mock.forbidden().connections();
        prepare(build);
        return true;
    }

    /** Called by the hook {@code verify.N.groovy}. */
    public final boolean after(int build, Map<String, Object> variables) throws IOException {
        open(build, variables);
        byte[] log = Files.readAllBytes(folder.resolve("build.log"));
        output = new String(log, memory.length, log.length - memory.length, StandardCharsets.UTF_8);
        messages = withoutDetails(output);
        check(build);
        if (checks == 0) {
            problems.add("the sample checks nothing after this build");
        }
        checkRequests();
        checkSecrets();
        if (!problems.isEmpty()) {
            throw new AssertionError(
                    folder.getFileName() + ", build " + build + ":\n  " + String.join("\n  ", problems));
        }
        return true;
    }

    private void open(int build, Map<String, Object> variables) throws IOException {
        folder = ((File) variables.get("basedir")).toPath();
        target = Path.of(variables.get("target").toString());
        credential = variables.get("credential").toString();
        @SuppressWarnings("unchecked")
        Map<String, Object> context = (Map<String, Object>) variables.get("context");
        userProperties = (Properties) context.get("userProperties");
        memory = (Memory) context.computeIfAbsent(Sample.class.getName(), key -> new Memory());
        token = variables.get("token").toString();
        memory.secrets.add(token);
        memory.secrets.add(credential);
        int[] ports = Arrays.stream(variables.get("ports").toString().split(","))
                .mapToInt(Integer::parseInt)
                .toArray();
        String name = folder.getFileName().toString();
        mock = MockPia.shared(new MockPia.Ports(ports[0], ports[1], ports[2], ports[3]), target.resolve("mock-tls"));
        part = mock.part(path(build));
        proxy = mock.proxy().host(name);
    }

    // Before a build

    /** The folder of the sample. */
    protected final Path folder() {
        return folder;
    }

    /** The build folder of the plugin. */
    protected final Path target() {
        return target;
    }

    /** The address of the mock for this sample. */
    protected final String address() {
        return mock.address(path(1));
    }

    /** An address to which nobody may connect, for a redirect. */
    protected final String forbiddenAddress() {
        return "http://127.0.0.1:" + mock.forbidden().port() + "/elsewhere";
    }

    /** The token that each build has in the variable {@code PIA_ID_TOKEN}. */
    protected final String token() {
        return token;
    }

    /** The credential for a request for a token. */
    protected final String credential() {
        return credential;
    }

    /** The mock, for the answers that it shall give instead of its own ones. */
    protected final MockPia.Part mock() {
        return part;
    }

    /** The proxy, for the hosts whose name begins with that of the sample. */
    protected final MockProxy.Host proxy() {
        return proxy;
    }

    /** Sets a property on the command line of the next builds. */
    protected final void property(String name, String value) {
        userProperties.setProperty(name, value);
    }

    protected final void write(String file, String content) throws IOException {
        Path path = folder.resolve(file);
        Files.createDirectories(path.getParent());
        // Maven 3.10 installs a file as a hard link. Writing into it would also change the installed one.
        Files.deleteIfExists(path);
        Files.writeString(path, content);
    }

    /** Copies a file of the documentation into the sample. Only the address of PIA becomes that of the mock. */
    protected final void example(String example, String file) throws IOException {
        String content = Files.readString(target.resolveSibling("docs/examples").resolve(example));
        write(file, content.replace("https://pia.example.org", mock.address(path(1))));
    }

    /** Writes an SBOM that states this product. The value {@code null} leaves out the name or the version. */
    protected final void sbom(String file, String name, String version) throws IOException {
        sbom(file, name, version, "1.6");
    }

    protected final void sbom(String file, String name, String version, String specVersion) throws IOException {
        write(file, sbomText(name, version, specVersion));
    }

    /** The smallest SBOM that is valid, unless a value is left out. */
    public static String sbomText(String name, String version, String specVersion) {
        return """
                {
                  "bomFormat": "CycloneDX",
                  "specVersion": "%s",
                  "version": 1,
                  "metadata": {
                    "component": { "type": "application"%s%s }
                  }
                }
                """.formatted(
                        specVersion,
                        name == null ? "" : ", \"name\": \"" + name + "\"",
                        version == null ? "" : ", \"version\": \"" + version + "\"");
    }

    /** Writes a file with a secret, which no build may change. The search leaves out only this file. */
    protected final void secretFile(String file, String content, String secret) throws IOException {
        write(file, content);
        memory.secrets.add(secret);
        memory.filesWithASecret.put(folder.resolve(file), content);
    }

    /** Says that a file of the sample contains the token of the variable or the login of a proxy on purpose. */
    protected final void leaveOut(String file) throws IOException {
        memory.filesWithASecret.put(folder.resolve(file), Files.readString(folder.resolve(file)));
    }

    /** Looks for this login at a proxy from now on. */
    protected final void login(String user, String password) {
        memory.logins.add(new String[] {user, password});
    }

    // After a build

    /** The complete output of the build. */
    protected final String output() {
        return output;
    }

    /** The output without the lines of the level DEBUG and without the traces of exceptions. */
    protected final String messages() {
        return messages;
    }

    /** Adds what another program has printed, so that all checks of the output also cover it. */
    protected final void addOutput(String text) {
        output += text;
        messages += withoutDetails(text);
    }

    protected final void problem(String text) {
        problems.add(text);
    }

    /** The messages contain each of these texts. */
    protected final void says(String... texts) {
        for (String text : texts) {
            expect(messages.contains(text), "this text is missing in the messages: " + text);
        }
    }

    protected final void saysNot(String... texts) {
        for (String text : texts) {
            expect(!messages.contains(text), "this text must not stand in the messages: " + text);
        }
    }

    protected final void saysTimes(int times, String text) {
        int found = messages.split(Pattern.quote(text), -1).length - 1;
        expect(
                found == times,
                "this text stands " + found + " times in the messages instead of " + times + ": " + text);
    }

    /** The messages contain these texts in this order. */
    protected final void saysInOrder(String... texts) {
        int from = 0;
        for (String text : texts) {
            int found = messages.indexOf(text, from);
            expect(found >= 0, "this text is missing or stands at another place in the messages: " + text);
            from = found < 0 ? from : found + text.length();
        }
    }

    /** The number of mistakes in the one message about them. */
    protected final void problems(int number) {
        says("No SBOM was sent. The plugin found " + number + (number == 1 ? " problem" : " problems")
                + " before it obtained a token:");
    }

    protected final void matches(String expression) {
        expect(
                Pattern.compile(expression, Pattern.MULTILINE).matcher(messages).find(),
                "nothing in the messages matches " + expression);
    }

    /** These texts do not even stand in the output of the level DEBUG. */
    protected final void nowhere(String... texts) {
        for (String text : texts) {
            expect(!output.contains(text), "this text must not stand in the output: " + text);
        }
    }

    /** The next upload that has arrived completely contains this SBOM, marked as the latest one. */
    protected final void sent(String productName, String productVersion, String file) throws IOException {
        sent(productName, productVersion, true, file);
    }

    protected final void sent(String productName, String productVersion, boolean latest, String file)
            throws IOException {
        checks++;
        String expected = "\"" + productName + "\" \"" + productVersion + "\" " + latest + " with " + file;
        if (sent == part.uploads().size()) {
            problems.add("this upload has not arrived: " + expected);
            return;
        }
        MockPia.Upload upload = part.uploads().get(sent++);
        expect(
                upload.productName().equals(productName)
                        && upload.productVersion().equals(productVersion)
                        && upload.latest().equals(latest)
                        && Arrays.equals(upload.sbom(), Files.readAllBytes(folder.resolve(file))),
                "upload " + sent + " contains \"" + upload.productName() + "\" \"" + upload.productVersion() + "\" "
                        + upload.latest() + " and " + upload.sbom().length + " bytes instead of " + expected);
    }

    /** The number of uploads that have begun, if some of them have not arrived completely. */
    protected final void begun(int number) {
        checks++;
        begun = number;
    }

    /** The number of requests for a token. Without this call, there must be none. */
    protected final void tokenRequests(int number) {
        checks++;
        tokenRequests = number;
    }

    /** The host with its port in each request at the proxy. Without this call, there must be none. */
    protected final void proxyRequests(String... targets) {
        checks++;
        proxyRequests = List.of(targets);
    }

    protected final void expect(boolean condition, String problem) {
        checks++;
        if (!condition) {
            problems.add(problem);
        }
    }

    private void checkRequests() {
        List<MockPia.Upload> uploads = part.uploads();
        for (MockPia.Upload upload : uploads.subList(sent, uploads.size())) {
            problems.add("an upload that the sample does not expect: \"" + upload.productName() + "\" \""
                    + upload.productVersion() + "\"");
        }
        int expectedBegun = begun < 0 ? sent : begun;
        if (part.begunUploads() != expectedBegun) {
            problems.add(part.begunUploads() + " uploads have begun instead of " + expectedBegun);
        }
        if (part.tokenRequests().size() != tokenRequests) {
            problems.add(part.tokenRequests().size() + " requests for a token instead of " + tokenRequests);
        }
        List<String> targets =
                proxy.requests().stream().map(request -> request.split(" ")[1]).toList();
        if (!targets.equals(proxyRequests)) {
            problems.add("requests at the proxy: " + targets + " instead of " + proxyRequests);
        }
        if (!part.otherRequests().isEmpty()) {
            problems.add("requests to another address: " + part.otherRequests());
        }
        int connections = mock.forbidden().connections() - memory.connections;
        if (connections != 0) {
            problems.add(connections + " connections to the port that nobody may use");
        }
        List<String> tokens = new ArrayList<>();
        for (MockPia.TokenRequest request : part.tokenRequests()) {
            checkTokenRequest(request);
            if (request.token() != null) {
                tokens.add(request.token());
            }
        }
        memory.secrets.addAll(tokens);
        for (int i = 0; i < uploads.size(); i++) {
            checkUpload(uploads.get(i), tokens.isEmpty() ? memory.secrets : Set.of(tokens.get(i)));
        }
    }

    /** contracts/identity-token.md, "Requesting a token". */
    private void checkTokenRequest(MockPia.TokenRequest request) {
        checkHeaders("a request for a token", request.headers(), TOKEN_REQUEST_HEADERS);
        if (!request.method().equals("GET")
                || !request.address().endsWith("audience=" + request.address().replaceFirst(".*[?&]audience=", ""))
                || request.audience().isEmpty()
                || !request.headers().get("Content-Length").equals("0")
                || !request.headers().get("Authorization").equals("Bearer " + credential)) {
            problems.add("a request for a token is not the one of the contract: " + request.method() + " "
                    + request.address());
        }
    }

    /** contracts/pia-sbom-upload.md, "Request". */
    private void checkUpload(MockPia.Upload upload, Set<String> tokens) {
        checkHeaders("an upload", upload.headers(), UPLOAD_HEADERS);
        if (!upload.headers().getOrDefault("Content-Type", "").equals("application/json")
                || !upload.fields().keySet().equals(UPLOAD_FIELDS)) {
            problems.add("an upload is not the one of the contract: "
                    + upload.headers().get("Content-Type") + " "
                    + upload.fields().keySet());
        }
        if (!tokens.contains(upload.token())) {
            problems.add("an upload does not contain the token that was obtained for it");
        }
    }

    private void checkHeaders(String request, Map<String, String> headers, Set<String> expected) {
        Set<String> names = new TreeSet<>();
        headers.keySet().forEach(name -> names.add(name.toLowerCase()));
        if (!names.equals(expected)
                || !"application/json".equals(headers.get("Accept"))
                || !"pia-maven-plugin".equals(headers.get("User-Agent"))) {
            problems.add(request + " has other headers than those of the contract: " + names);
        }
    }

    private void checkSecrets() throws IOException {
        for (String command : COMMANDS) {
            if (output.contains(command)) {
                problems.add("a control character or a command in the output: " + command.replace("\u001b", "ESC"));
            }
        }
        TokenSearch search = new TokenSearch();
        memory.secrets.forEach(search::add);
        memory.logins.forEach(login -> search.addLogin(login[0], login[1]));
        for (Map.Entry<Path, String> file : memory.filesWithASecret.entrySet()) {
            if (!Files.readString(file.getKey()).equals(file.getValue())) {
                problems.add("a build has changed " + folder.relativize(file.getKey()));
            }
        }
        Set<Path> exceptions = new HashSet<>(memory.filesWithASecret.keySet());
        exceptions.add(folder.resolve("build.log"));
        problems.addAll(search.inOutput(output));
        problems.addAll(search.inFiles(folder, exceptions));
    }

    /** Maven prints the whole configuration at the level DEBUG, and the trace of an exception repeats its message. */
    private static String withoutDetails(String output) {
        StringBuilder messages = new StringBuilder();
        boolean details = false;
        for (String line : output.split("\n", -1)) {
            if (LEVEL.matcher(line).matches()) {
                details = line.startsWith("[DEBUG]");
            } else if (TRACE.matcher(line).matches()) {
                details = true;
            }
            if (!details) {
                messages.append(line).append('\n');
            }
        }
        return messages.toString();
    }
}
