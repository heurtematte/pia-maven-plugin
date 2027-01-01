package org.eclipse.csi.pia.mock;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Plays the two addresses of GitLab that the documented publication job calls: publication-job.md, "GitLab CI". Like
 * GitLab, it returns the newest jobs first and 20 at a time, with the fields in the same order.
 */
public final class MockGitLab implements AutoCloseable {
    private static final Pattern LIST = Pattern.compile("/api/v4/projects/42/pipelines/7/jobs");
    private static final Pattern ARCHIVE = Pattern.compile("/api/v4/jobs/(\\d+)/artifacts");

    /**
     * A job of the pipeline.
     *
     * @param archive its files, or an empty text of bytes if it has none
     * @param cut whether the connection is lost in the middle of these files
     * @param elsewhere whether the server redirects to another address
     */
    public record Job(
            int id,
            String name,
            String status,
            String stage,
            String user,
            byte[] archive,
            boolean cut,
            boolean elsewhere) {
        public Job withStatus(String value) {
            return new Job(id, name, value, stage, user, archive, cut, elsewhere);
        }

        /** The name of the stage and of the person who has started the job. */
        public Job withStageAndUser(String value) {
            return new Job(id, name, status, value, value, archive, cut, elsewhere);
        }

        public Job withArchive(byte[] value) {
            return new Job(id, name, status, stage, user, value, cut, elsewhere);
        }

        public Job thatIsCut() {
            return new Job(id, name, status, stage, user, archive, true, elsewhere);
        }

        public Job thatIsElsewhere() {
            return new Job(id, name, status, stage, user, archive, cut, true);
        }

        private String json() {
            return """
                    {"id":%d,"status":"%s","stage":"%s","name":"%s","ref":"main","tag":false,"coverage":null,\
                    "user":{"id":3,"username":"%s","name":"%s","state":"active"},\
                    "commit":{"id":"27dbb258","title":"A change","author_name":"%s"},\
                    "pipeline":{"id":7,"status":"running","source":"push"},"artifacts":[]}\
                    """.formatted(id, status, stage, name, user, user, user);
        }
    }

    public static Job job(int id, String name) {
        return new Job(id, name, "success", "a-stage", "somebody", new byte[0], false, false);
    }

    private final HttpServer server;
    private final String token;
    private final Map<Integer, Job> jobs = new HashMap<>();
    private final List<String> requests = new CopyOnWriteArrayList<>();

    /** @param token the token of the publication job, without which this server answers nothing */
    public MockGitLab(String token) throws IOException {
        this.token = token;
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/", this::answer);
        server.start();
    }

    public MockGitLab job(Job job) {
        jobs.put(job.id(), job);
        return this;
    }

    /** The value of {@code CI_API_V4_URL}. */
    public String address() {
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/api/v4";
    }

    /** The path of every request, in their order. */
    public List<String> requests() {
        return List.copyOf(requests);
    }

    @Override
    public void close() {
        server.stop(0);
    }

    private void answer(HttpExchange exchange) throws IOException {
        try (exchange) {
            String path = exchange.getRequestURI().getPath();
            requests.add(path);
            Matcher archive = ARCHIVE.matcher(path);
            if (!token.equals(exchange.getRequestHeaders().getFirst("JOB-TOKEN"))) {
                send(exchange, 401, "{\"message\":\"401 Unauthorized\"}".getBytes(StandardCharsets.UTF_8));
            } else if (LIST.matcher(path).matches()) {
                String query = String.valueOf(exchange.getRequestURI().getQuery());
                send(exchange, 200, list(query).getBytes(StandardCharsets.UTF_8));
            } else if (archive.matches() && jobs.containsKey(Integer.valueOf(archive.group(1)))) {
                sendArchive(exchange, jobs.get(Integer.valueOf(archive.group(1))));
            } else {
                send(exchange, 404, "{\"message\":\"404 Not found\"}".getBytes(StandardCharsets.UTF_8));
            }
        }
    }

    private String list(String query) {
        Matcher number = Pattern.compile("(?:^|&)per_page=(\\d+)").matcher(query);
        int limit = number.find() ? Math.min(100, Integer.parseInt(number.group(1))) : 20;
        return jobs.values().stream()
                .filter(job -> !query.contains("scope=success") || job.status().equals("success"))
                .sorted(Comparator.comparing(Job::id).reversed())
                .limit(limit)
                .map(Job::json)
                .collect(Collectors.joining(",", "[", "]"));
    }

    private void sendArchive(HttpExchange exchange, Job job) throws IOException {
        if (job.elsewhere()) {
            exchange.getResponseHeaders().add("Location", "/elsewhere");
            send(exchange, 302, new byte[0]);
        } else if (job.archive().length == 0) {
            send(exchange, 404, "{\"message\":\"404 Not found\"}".getBytes(StandardCharsets.UTF_8));
        } else if (job.cut()) {
            exchange.sendResponseHeaders(200, job.archive().length);
            exchange.getResponseBody().write(job.archive(), 0, job.archive().length / 2);
            exchange.getResponseBody().flush();
        } else {
            send(exchange, 200, job.archive());
        }
    }

    private static void send(HttpExchange exchange, int status, byte[] body) throws IOException {
        exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
        if (body.length > 0) {
            exchange.getResponseBody().write(body);
        }
    }

    /** All files below a folder. A link stays a link. */
    public static byte[] archive(Path folder) throws IOException {
        Map<String, String> files = new LinkedHashMap<>();
        Set<String> links = new HashSet<>();
        try (Stream<Path> all = Files.walk(folder)) {
            for (Path file : all.sorted().toList()) {
                String name = folder.relativize(file).toString();
                if (Files.isSymbolicLink(file)) {
                    links.add(name);
                    files.put(name, Files.readSymbolicLink(file).toString());
                } else if (Files.isRegularFile(file)) {
                    files.put(name, Files.readString(file, StandardCharsets.ISO_8859_1));
                }
            }
        }
        return archive(files, links);
    }

    /**
     * An archive in the format ZIP with exactly these names, also with those that lead out of a folder.
     *
     * @param files the names with the content
     * @param links the names of the files that are links. Their content is the target
     */
    public static byte[] archive(Map<String, String> files, Set<String> links) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        List<Boolean> areLinks = new ArrayList<>();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (Map.Entry<String, String> file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.ISO_8859_1));
                areLinks.add(links.contains(file.getKey()));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return withKindOfFiles(bytes.toByteArray(), areLinks);
    }

    /** Java writes no kind of file into an archive. It stands in the list at the end, in the form of Unix. */
    private static byte[] withKindOfFiles(byte[] archive, List<Boolean> areLinks) {
        ByteBuffer zip = ByteBuffer.wrap(archive).order(ByteOrder.LITTLE_ENDIAN);
        int entry = zip.getInt(archive.length - 22 + 16);
        for (boolean isLink : areLinks) {
            zip.put(entry + 5, (byte) 3);
            zip.putInt(entry + 38, (isLink ? 0120777 : 0100644) << 16);
            entry += 46 + zip.getShort(entry + 28) + zip.getShort(entry + 30) + zip.getShort(entry + 32);
        }
        return archive;
    }
}
