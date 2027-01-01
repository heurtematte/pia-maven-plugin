package org.eclipse.csi.pia.samples;

import java.io.IOException;
import java.util.List;
import org.eclipse.csi.pia.project.Examples.Platform;

/** Story 7, scenario 11: the documented job of each platform in a project with several modules, whose parent POM is docs/examples/parent-pom.xml. The files of the build job also contain a changed POM and a .mvn folder. */
public final class S711OnlyTheSboms extends JobSample {
    private String pom(String module, boolean foreign) {
        String parent = module.isEmpty()
                ? "<artifactId>my-parent</artifactId><version>7</version><relativePath/>"
                : "<artifactId>my-product</artifactId><version>1.1.0</version>";
        String more = module.isEmpty()
                ? "<modules><module>core</module><module>api</module></modules><properties><sample>"
                        + folder().getFileName() + "</sample></properties>"
                : "";
        String name = foreign ? "<build><finalName>foreign</finalName></build>" : "";
        return "<project><modelVersion>4.0.0</modelVersion><parent><groupId>org.example</groupId>" + parent
                + "</parent><artifactId>my-" + (module.isEmpty() ? "product" : module) + "</artifactId>"
                + (module.isEmpty() ? "<version>1.1.0</version>" : "") + "<packaging>pom</packaging>" + more + name
                + "</project>";
    }

    @Override
    protected void prepare(int build) throws IOException {
        for (String folder : List.of("reviewed", "files")) {
            for (String module : List.of("", "core", "api")) {
                write(folder + "/" + module + "/pom.xml", pom(module, folder.equals("files")));
            }
        }
        settings("reviewed", central().toUri().toString());
        write("files/.mvn/extensions.xml", EXTENSIONS);
        write("files/.mvn/maven.config", "-Dpia.productName=foreign\n");
        sbom("files/target/bom.json", "my-product", "1.1.0");
        sbom("files/core/target/bom.json", "my-core", "1.1.0");
        sbom("files/api/target/bom.json", "my-api", "1.1.0");
    }

    @Override
    protected void check(int build) throws IOException {
        Platform platform = Platform.values()[build - 1];
        String output = job(platform, platform.example(), "reviewed", "files", true);

        sent("my-api", "1.1.0", "files/api/target/bom.json");
        sent("my-core", "1.1.0", "files/core/target/bom.json");
        sent("my-product", "1.1.0", "files/target/bom.json");
        tokenRequests(platform == Platform.GITHUB_ACTIONS ? 3 : 0);
        expect(!output.contains(TRACE), "foreign code ran");
    }
}
