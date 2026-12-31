package org.eclipse.csi.pia.sbom;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.StreamSupport;

/**
 * A pattern in the notation that Maven uses: {@code *} stands for any characters of a name, {@code ?} for one of them,
 * and {@code **} for any number of folders, also none. The patterns of the JDK would not find the file
 * {@code target/bom.json} with {@code **}{@code /target/bom.json}.
 */
public final class FilePattern {
    /** The folders and files that Maven leaves out too. A branch can have the name of an SBOM. */
    private static final Set<String> VERSION_CONTROL = Set.of(
            ".git",
            ".svn",
            ".hg",
            ".bzr",
            "CVS",
            "RCS",
            "SCCS",
            "vssver.scc",
            "project.pj",
            "BitKeeper",
            "ChangeSet",
            "_darcs",
            ".darcsrepo",
            ".arch-ids",
            ".metadata");

    private static final Pattern BACKUP = Pattern.compile(".*~|#.*#|\\.#.*|%.*%|\\._.*");
    private static final String ANY_FOLDERS = "**";

    /** The part in front of the first name with a wildcard. */
    private final String beginning;

    private final List<String> names;

    /**
     * What a search has found.
     *
     * @param files the files in a fixed order, sorted by the characters of their paths
     * @param unreadable the folders in which nobody could look
     */
    public record Found(List<Path> files, List<Path> unreadable) {}

    /**
     * Reads a pattern.
     *
     * @param text a text that {@linkplain #isPattern is a pattern}. A backslash counts as a slash
     */
    public FilePattern(String text) {
        String pattern = text.replace('\\', '/');
        int wildcard = IntStream.range(0, pattern.length())
                .filter(i -> isWildcard(pattern.charAt(i)))
                .findFirst()
                .orElse(pattern.length());
        int start = pattern.lastIndexOf('/', wildcard) + 1;
        beginning = pattern.substring(0, start);
        String rest = pattern.substring(start) + (pattern.endsWith("/") ? ANY_FOLDERS : "");
        names = Pattern.compile("/+")
                .splitAsStream(rest)
                .filter(name -> !name.equals("."))
                .toList();
    }

    /**
     * Tells a pattern from a path.
     *
     * @param text the text of the element {@code <file>}
     * @return true if it contains a wildcard
     */
    public static boolean isPattern(String text) {
        return text.chars().anyMatch(FilePattern::isWildcard);
    }

    private static boolean isWildcard(int character) {
        return character == '*' || character == '?';
    }

    /**
     * Tells whether the pattern leads out of a folder. This does not search for files.
     *
     * @param folder the real path of the folder of the project
     * @return true if the pattern looks for files elsewhere
     */
    public boolean leadsOutOf(Path folder) {
        return names.contains("..")
                || start(folder)
                        .filter(start ->
                                !start.startsWith(folder) && !RealPath.of(start).startsWith(folder))
                        .isPresent();
    }

    private Optional<Path> start(Path folder) {
        try {
            return Optional.of(folder.resolve(beginning).normalize());
        } catch (InvalidPathException e) {
            return Optional.empty(); // No file has such a name.
        }
    }

    /**
     * Searches in the folder of a project and below it. It follows no links to folders.
     *
     * @param folder the real path of the folder
     * @return the files, and the folders that it could not read
     */
    public Found find(Path folder) {
        Optional<Path> start = start(folder).filter(Files::isDirectory);
        if (start.isEmpty() || leadsOutOf(folder)) {
            return new Found(List.of(), List.of());
        }
        Path real = RealPath.of(start.get());
        boolean throughALink = start.get().startsWith(folder) && !start.get().equals(real);
        if (throughALink || names(folder.relativize(real)).stream().anyMatch(VERSION_CONTROL::contains)) {
            return new Found(List.of(), List.of());
        }
        Search search = new Search(real);
        try {
            Files.walkFileTree(real, search);
        } catch (IOException e) {
            search.unreadable.add(real);
        }
        Collections.sort(search.unreadable);
        return new Found(List.copyOf(search.files.values()), List.copyOf(search.unreadable));
    }

    private final class Search extends SimpleFileVisitor<Path> {
        private final Path start;
        private final Map<String, Path> files = new TreeMap<>();
        private final List<Path> unreadable = new ArrayList<>();

        Search(Path start) {
            this.start = start;
        }

        private List<String> below(Path path) {
            return path.equals(start) ? List.of() : names(start.relativize(path));
        }

        @Override
        public FileVisitResult preVisitDirectory(Path directory, BasicFileAttributes attributes) {
            List<String> path = below(directory);
            boolean wanted = path.isEmpty() || !VERSION_CONTROL.contains(last(path)) && canLeadToAFile(names, path);
            return wanted ? FileVisitResult.CONTINUE : FileVisitResult.SKIP_SUBTREE;
        }

        @Override
        public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) {
            List<String> path = below(file);
            String name = last(path);
            if (!VERSION_CONTROL.contains(name)
                    && !BACKUP.matcher(name).matches()
                    && matches(names, path)
                    && Files.isRegularFile(file)) {
                files.put(String.join("/", path), file);
            }
            return FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult visitFileFailed(Path file, IOException reason) {
            // The JDK tries to open a folder before it asks whether the pattern needs it.
            List<String> path = below(file);
            if (path.isEmpty() || !VERSION_CONTROL.contains(last(path)) && canLeadToAFile(names, path)) {
                unreadable.add(file);
            }
            return FileVisitResult.CONTINUE;
        }

        @Override
        public FileVisitResult postVisitDirectory(Path directory, IOException reason) {
            if (reason != null) {
                unreadable.add(directory);
            }
            return FileVisitResult.CONTINUE;
        }
    }

    private static List<String> names(Path path) {
        return StreamSupport.stream(path.spliterator(), false)
                .map(Path::toString)
                .collect(Collectors.toList());
    }

    private static String last(List<String> path) {
        return path.get(path.size() - 1);
    }

    private static List<String> rest(List<String> list) {
        return list.subList(1, list.size());
    }

    private static boolean matches(List<String> pattern, List<String> path) {
        if (pattern.isEmpty()) {
            return path.isEmpty();
        }
        if (pattern.get(0).equals(ANY_FOLDERS)) {
            return matches(rest(pattern), path) || !path.isEmpty() && matches(pattern, rest(path));
        }
        return !path.isEmpty() && matches(pattern.get(0), path.get(0)) && matches(rest(pattern), rest(path));
    }

    /** Tells whether a file below this folder can still match. */
    private static boolean canLeadToAFile(List<String> pattern, List<String> folder) {
        if (pattern.isEmpty()) {
            return false;
        }
        return folder.isEmpty()
                || pattern.get(0).equals(ANY_FOLDERS)
                || matches(pattern.get(0), folder.get(0)) && canLeadToAFile(rest(pattern), rest(folder));
    }

    /** Compares one name. After a difference, it goes back to the last {@code *} and lets it stand for one more. */
    private static boolean matches(String pattern, String name) {
        int inPattern = 0;
        int inName = 0;
        int star = -1;
        int afterStar = 0;
        while (inName < name.length()) {
            char wanted = inPattern < pattern.length() ? pattern.charAt(inPattern) : 0;
            if (wanted == '*') {
                star = inPattern++;
                afterStar = inName;
            } else if (inPattern < pattern.length() && (wanted == '?' || wanted == name.charAt(inName))) {
                inPattern++;
                inName++;
            } else if (star >= 0) {
                inPattern = star + 1;
                inName = ++afterStar;
            } else {
                return false;
            }
        }
        return pattern.chars().skip(inPattern).allMatch(rest -> rest == '*');
    }
}
