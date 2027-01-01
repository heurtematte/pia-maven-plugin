package org.eclipse.csi.pia.publish;

import java.nio.file.Path;
import java.util.Optional;
import org.eclipse.csi.pia.publish.ProjectSettings.Project;
import org.eclipse.csi.pia.sbom.CheckedSbom;
import org.eclipse.csi.pia.sbom.CycloneDxReader;
import org.eclipse.csi.pia.sbom.SbomProblem;
import org.eclipse.csi.pia.service.SbomUpload;
import org.eclipse.csi.pia.text.Text;

/** A file that the publication sends, or leaves out, with the values that PIA receives. */
final class SelectedSbom {
    /** What has become of an SBOM. */
    enum State {
        /** An entry selects it. */
        FOUND("not checked"),
        /** An option holds it back. */
        LEFT_OUT("left out"),
        /** It has passed all checks. */
        READY("not published"),
        /** The token has passed its check, and the call to PIA begins. */
        BEING_SENT("unknown"),
        /** PIA has accepted it. */
        ACCEPTED("accepted"),
        /** PIA does not have it. */
        NOT_PUBLISHED("not published"),
        /** PIA may have it. */
        UNKNOWN("unknown"),
        /** The publication has ended before its turn. */
        NOT_ATTEMPTED("not attempted");

        private final String words;

        State(String words) {
            this.words = words;
        }

        /** Returns the words for a message. */
        @Override
        public String toString() {
            return words;
        }
    }

    private static final CheckedSbom NOT_READ = new CheckedSbom(new byte[0], "", "", "", "");

    private final Path file;
    private final String shownFile;
    private final ProjectSettings selectedBy;
    private final SbomEntry entry;
    private final Optional<Project> owner;
    private final OptionValue productName;
    private final OptionValue productVersion;
    private final boolean latest;
    private long size;
    private CheckedSbom checked = NOT_READ;
    private State state = State.FOUND;
    private String reason = "";

    /**
     * Selects a file.
     *
     * @param file its real path, by which the plugin recognizes a file that is selected twice
     * @param shownFile its path for messages
     * @param selectedBy the project whose list contains the entry
     * @param entry the entry
     * @param owner the project to which the SBOM belongs, if there is one. It supplies the default name and version
     * @param productName the name for PIA. It can still have a problem, as long as the SBOM is only {@link State#FOUND}
     * @param productVersion the version for PIA, likewise
     * @param latest whether to ask PIA to mark this version as the latest one
     */
    SelectedSbom(
            Path file,
            String shownFile,
            ProjectSettings selectedBy,
            SbomEntry entry,
            Optional<Project> owner,
            OptionValue productName,
            OptionValue productVersion,
            boolean latest) {
        this.file = file;
        this.shownFile = shownFile;
        this.selectedBy = selectedBy;
        this.entry = entry;
        this.owner = owner;
        this.productName = productName;
        this.productVersion = productVersion;
        this.latest = latest;
    }

    /** Reads the size first, because a message has to name it if the content does not fit into the memory. */
    void read() throws SbomProblem {
        size = CycloneDxReader.size(file);
        checked = CycloneDxReader.read(file);
    }

    /** Whether the file is a valid SBOM. Before that, nobody knows what it states. */
    boolean isRead() {
        return checked != NOT_READ;
    }

    /** Gives the memory back. All other facts stay for the messages. */
    void forgetContent() {
        if (isRead()) {
            checked = new CheckedSbom(
                    new byte[0],
                    checked.sha256(),
                    checked.specVersion(),
                    checked.statedName(),
                    checked.statedVersion());
        }
    }

    void state(State newState) {
        state = newState;
    }

    /** Holds the SBOM back because of an option. */
    void leaveOut(String why) {
        state = State.LEFT_OUT;
        reason = why;
    }

    /** The option that holds the SBOM back, or an empty text. */
    String reason() {
        return reason;
    }

    SbomUpload upload() {
        return new SbomUpload(productName.value(), productVersion.value(), latest, checked.content());
    }

    /** The product and its version, as a message shows them. */
    String product() {
        return Text.name(productName.value()) + " " + Text.name(productVersion.value());
    }

    Path file() {
        return file;
    }

    String shownFile() {
        return Text.name(shownFile);
    }

    ProjectSettings selectedBy() {
        return selectedBy;
    }

    SbomEntry entry() {
        return entry;
    }

    Optional<Project> owner() {
        return owner;
    }

    OptionValue productName() {
        return productName;
    }

    OptionValue productVersion() {
        return productVersion;
    }

    boolean latest() {
        return latest;
    }

    long size() {
        return size;
    }

    CheckedSbom checked() {
        return checked;
    }

    State state() {
        return state;
    }
}
