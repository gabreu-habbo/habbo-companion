package gbuild.presets;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Brings the presets of an installed G-Presets into G-Build. Both use the same preset files; each extension just
 * keeps them in its own folder ({@code Extensions/<name>/extension/presets}).
 */
public final class GPresetsImport {

    public record Result(int copied, int skipped) {}

    private GPresetsImport() {}

    /** G-Presets' preset folder in the same Extensions folder as {@code ourPresets}, if it is installed. */
    public static Optional<Path> find(Path ourPresets) throws IOException {
        return findAll(ourPresets, List.of()).stream().filter(p -> name(p).startsWith("G-Presets")).findFirst();
    }

    /**
     * Every G-Presets and G-Build preset folder to bring in: the Extensions folder next to {@code ourPresets} (the
     * G-Earth extension) and, for the installed app, any G-Earth kept in {@code roots} (Downloads, Documents,
     * Desktop) up to two folders down. Never {@code ourPresets} itself.
     */
    public static List<Path> findAll(Path ourPresets, List<Path> roots) {
        Path own = ourPresets.toAbsolutePath().normalize();
        Set<Path> extensions = new LinkedHashSet<>();
        Path next = own.getParent() == null || own.getParent().getParent() == null ? null : own.getParent().getParent().getParent();
        if (next != null) extensions.add(next);
        for (Path r : roots) {
            extensions.add(r.resolve("Extensions"));
            for (Path a : children(r)) {
                extensions.add(a.resolve("Extensions"));
                for (Path b : children(a)) extensions.add(b.resolve("Extensions"));
            }
        }
        return new ArrayList<>(presetsIn(extensions, own));
    }

    /**
     * The preset folders in a folder the person picked: the folder itself when it holds preset files, a G-Presets or
     * G-Build extension folder, an Extensions folder, or a G-Earth folder (up to two folders down). Never
     * {@code ourPresets}.
     */
    public static List<Path> inPicked(Path picked, Path ourPresets) {
        Path own = ourPresets.toAbsolutePath().normalize();
        Path pick = picked.toAbsolutePath().normalize();
        Set<Path> found = new LinkedHashSet<>();
        for (Path c : List.of(pick, pick.resolve("presets"), pick.resolve("extension").resolve("presets"))) {
            Path n = c.normalize();
            if (hasPresets(n) && !n.equals(own)) found.add(n);
        }
        if (!found.isEmpty()) return new ArrayList<>(found);
        Set<Path> extensions = new LinkedHashSet<>();
        extensions.add(pick);
        extensions.add(pick.resolve("Extensions"));
        for (Path a : children(pick)) {
            extensions.add(a.resolve("Extensions"));
            for (Path b : children(a)) extensions.add(b.resolve("Extensions"));
        }
        return new ArrayList<>(presetsIn(extensions, own));
    }

    private static Set<Path> presetsIn(Set<Path> extensions, Path own) {
        Set<Path> found = new LinkedHashSet<>();
        for (Path ext : extensions) {
            for (Path d : children(ext)) {
                String n = d.getFileName().toString();
                if (!n.startsWith("G-Presets") && !n.startsWith("G-Build")) continue;
                Path p = d.resolve("extension").resolve("presets").toAbsolutePath().normalize();
                if (Files.isDirectory(p) && !p.equals(own)) found.add(p);
            }
        }
        return found;
    }

    private static boolean hasPresets(Path dir) {
        if (!Files.isDirectory(dir)) return false;
        try (DirectoryStream<Path> s = Files.newDirectoryStream(dir, "*.json")) {
            return s.iterator().hasNext();
        } catch (IOException | RuntimeException e) {
            return false;
        }
    }

    private static String name(Path presets) {
        return presets.getParent().getParent().getFileName().toString();
    }

    private static List<Path> children(Path dir) {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(dir)) return out;
        try (DirectoryStream<Path> s = Files.newDirectoryStream(dir, Files::isDirectory)) {
            for (Path p : s) out.add(p);
        } catch (IOException | RuntimeException ignored) {
            // a folder Windows will not list (no access): skip it
        }
        return out;
    }

    /** Copies the preset files G-Build does not have yet; one with the same name is never overwritten. */
    public static Result copy(Path from, Path to) throws IOException {
        Files.createDirectories(to);
        int copied = 0, skipped = 0;
        try (DirectoryStream<Path> files = Files.newDirectoryStream(from, "*.json")) {
            for (Path f : files) {
                if (!Files.isRegularFile(f)) continue;
                Path target = to.resolve(f.getFileName().toString());
                if (Files.exists(target)) { skipped++; continue; }
                Files.copy(f, target);
                copied++;
            }
        }
        return new Result(copied, skipped);
    }
}
