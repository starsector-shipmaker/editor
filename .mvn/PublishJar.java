import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Keep the previous archive readable by running editors that load classes lazily. */
class PublishJar {
    public static void main(String[] args) throws IOException {
        Files.move(Path.of(args[0]), Path.of(args[1]),
                StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }
}
