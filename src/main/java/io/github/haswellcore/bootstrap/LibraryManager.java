package io.github.haswellcore.bootstrap;

import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.CodeSource;

/**
 * Locates the shipped libraries on disk.
 *
 * <p>Library auto-download at startup has been removed. Libraries are shipped in the
 * release {@code libraries.zip} (extracted next to the jar) or resolved through the jar's
 * own {@code Class-Path}; nothing is fetched over the network at runtime. The methods
 * here are kept only so {@link DeferredLibraries} can find and attach the libraries
 * that are deliberately left off the jar's {@code Class-Path}.</p>
 */
public class LibraryManager {

    /**
     * The {@code libraries} folder next to the server jar, where the shipped libraries are
     * picked up from. The JVM resolves the jar's {@code Class-Path} against the jar's own
     * folder, not the working directory, so this is the only place a library can be loaded from.
     */
    public static final Path LIBRARY_ROOT = findLibraryRoot();

    private static Path findLibraryRoot() {
        CodeSource source = LibraryManager.class.getProtectionDomain().getCodeSource();
        if (source != null && source.getLocation() != null) {
            try {
                Path location = Paths.get(source.getLocation().toURI());
                if (Files.isRegularFile(location)) {
                    return location.getParent().resolve("libraries").toAbsolutePath();
                }
            } catch (URISyntaxException | RuntimeException notALocalFile) {
            }
        }
        return Paths.get("libraries").toAbsolutePath(); //not running from a jar, as in the dev workspace
    }

    /** Where {@code group:artifact:version} sits under a library root. */
    public static Path resolveJar(Path libraryRoot, String library) {
        return libraryRoot.resolve(relativeJarPath(library)).normalize().toAbsolutePath();
    }

    private static String relativeJarPath(String library) {
        String[] identifiers = library.split(":");
        if (identifiers.length != 3) {
            throw new IllegalArgumentException("Invalid identifier " + library);
        }
        return String.format("./%1$s/%2$s/%3$s/%2$s-%3$s.jar", identifiers[0].replace('.', '/'),
                identifiers[1], identifiers[2]);
    }
}
