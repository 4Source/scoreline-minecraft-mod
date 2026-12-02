package io.github.foursource.scoreline.tools.release;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

public class LogoExportTest {
    private static final String SQUARE = """
            <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 10 10"><rect width="10" height="10" fill="#5fe08a"/></svg>
            """;

    @TempDir
    Path dir;

    /**
     * Bug: the size is ignored and the PNG keeps the SVG's own size
     */
    @Test
    void t268_exportsAtTheGivenSize() throws Exception {
        Path svg = Files.writeString(dir.resolve("square.svg"), SQUARE);
        Path png = dir.resolve("square.png");

        LogoExport.export(svg, png, 64);

        BufferedImage image = ImageIO.read(png.toFile());
        assertEquals(64, image.getWidth());
        assertEquals(64, image.getHeight());
    }

    /**
     * Bug: a missing SVG gives a silent empty output or an error that does not say which file
     */
    @Test
    void t269_missingSvgNamesThePath() {
        Path svg = dir.resolve("missing.svg");
        Path png = dir.resolve("missing.png");

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> LogoExport.export(svg, png, 64));
        assertTrue(e.getMessage().contains(svg.toString()), e.getMessage());
        assertFalse(Files.exists(png));
    }

    /**
     * Bug: the export fails on a clean checkout, where the target folder does not exist yet
     */
    @Test
    void t270_createsTheTargetFolder() throws Exception {
        Path svg = Files.writeString(dir.resolve("square.svg"), SQUARE);
        Path png = dir.resolve("a").resolve("b").resolve("square.png");

        LogoExport.export(svg, png, 32);

        assertEquals(32, ImageIO.read(png.toFile()).getWidth());
    }
}
