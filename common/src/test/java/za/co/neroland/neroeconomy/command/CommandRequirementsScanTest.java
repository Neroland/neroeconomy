package za.co.neroland.neroeconomy.command;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

/**
 * Minecraft 26.4 (and Fabric API on 26.4) accept only a {@code Commands.hasPermission(...)} check as a command node's
 * requirement: a lambda, a method reference or a composed predicate in {@code .requires(...)} crashes world creation.
 * This scans every server-side source for {@code .requires(} and allows only a direct
 * {@code Commands.hasPermission(...)} call. Anything else belongs in the command's {@code executes}.
 */
class CommandRequirementsScanTest {

    /** Helpers {@code .requires(...)} may take besides a direct call: none, every node calls it directly. */
    private static final Set<String> ALLOWED = Set.of();

    private static final String[] SOURCE_ROOTS = {
            "common/src/main/java", "fabric/src/main/java", "forge/src/main/java", "neoforge/src/main/java"};

    @Test
    void everyRequirementIsAPermissionCheck() throws IOException {
        Path repo = repoRoot();
        List<String> bad = new ArrayList<>();
        int seen = 0;
        for (String root : SOURCE_ROOTS) {
            Path dir = repo.resolve(root);
            if (!Files.isDirectory(dir)) {
                continue;
            }
            List<Path> files;
            try (Stream<Path> walk = Files.walk(dir)) {
                files = walk.filter(p -> p.toString().endsWith(".java")).toList();
            }
            for (Path file : files) {
                String src = Files.readString(file);
                // Fabric client command builders are not validated; they are not server command nodes.
                if (src.contains("FabricClientCommandSource")) {
                    continue;
                }
                int from = 0;
                while (true) {
                    int at = src.indexOf(".requires(", from);
                    if (at < 0) {
                        break;
                    }
                    int open = at + ".requires(".length();
                    int close = closingParen(src, open);
                    String arg = src.substring(open, close).strip();
                    from = close;
                    if (inComment(src, at)) {
                        continue;
                    }
                    seen++;
                    boolean ok = ALLOWED.contains(arg)
                            || (arg.startsWith("Commands.hasPermission(") && !arg.contains("->")
                                    && !arg.contains("::"));
                    if (!ok) {
                        bad.add(repo.relativize(file) + ": .requires(" + arg + ")");
                    }
                }
            }
        }
        assertTrue(seen > 0, "no .requires( found; the scan is not reading the command sources");
        assertTrue(bad.isEmpty(), "requirements Minecraft 26.4 refuses (check in executes instead): " + bad);
    }

    private static int closingParen(String src, int open) {
        int depth = 1;
        for (int i = open; i < src.length(); i++) {
            char c = src.charAt(i);
            if (c == '(') {
                depth++;
            } else if (c == ')' && --depth == 0) {
                return i;
            }
        }
        throw new IllegalStateException("unbalanced .requires( at " + open);
    }

    /** True when the match sits on a line comment or a block-comment line (including disabled Stonecutter code). */
    private static boolean inComment(String src, int at) {
        int lineStart = src.lastIndexOf('\n', at) + 1;
        String before = src.substring(lineStart, at).strip();
        if (before.startsWith("//") || before.startsWith("*") || before.contains("/*")) {
            return true;
        }
        int lastOpen = src.lastIndexOf("/*", at);
        int lastClose = src.lastIndexOf("*/", at);
        return lastOpen > lastClose;
    }

    private static Path repoRoot() {
        Path dir = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            if (Files.isDirectory(p.resolve("common/src/main/java/za/co/neroland/neroeconomy"))) {
                return p;
            }
        }
        throw new IllegalStateException("repository root not found above " + dir);
    }
}
