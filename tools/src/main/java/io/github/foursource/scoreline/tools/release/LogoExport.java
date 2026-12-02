package io.github.foursource.scoreline.tools.release;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.apache.batik.transcoder.TranscoderException;
import org.apache.batik.transcoder.TranscoderInput;
import org.apache.batik.transcoder.TranscoderOutput;
import org.apache.batik.transcoder.image.PNGTranscoder;

/**
 * Renders an SVG to a square PNG with Apache Batik, so the logo's PNGs come from the SVG master on any system.
 */
public final class LogoExport {
    private LogoExport() {}

    /**
     * Writes {@code svg} as a PNG of {@code size} pixels, creating the target folder if needed.
     * <p>
     * Both sides are given to Batik: for an SVG with only a viewBox, it takes 400 px for a side it is not told.
     *
     * @throws IllegalArgumentException if {@code svg} is not a file
     */
    public static void export(Path svg, Path png, int size) throws IOException, TranscoderException {
        if (!Files.isRegularFile(svg)) {
            throw new IllegalArgumentException("SVG not found: " + svg);
        }
        Files.createDirectories(png.toAbsolutePath().getParent());
        PNGTranscoder transcoder = new PNGTranscoder();
        transcoder.addTranscodingHint(PNGTranscoder.KEY_WIDTH, (float) size);
        transcoder.addTranscodingHint(PNGTranscoder.KEY_HEIGHT, (float) size);
        try (OutputStream out = Files.newOutputStream(png)) {
            transcoder.transcode(new TranscoderInput(svg.toUri().toString()), new TranscoderOutput(out));
        }
    }
}
