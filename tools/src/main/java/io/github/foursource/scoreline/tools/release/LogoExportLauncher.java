package io.github.foursource.scoreline.tools.release;

import java.nio.file.Path;

/**
 * Writes every PNG of the logo from the SVG masters in {@code docs/assets/}. It holds nothing but the list of exports, so the coverage gate of {@code tools} can leave it out;
 * {@code ./gradlew :tools:exportLogo} starts it in the repository root.
 */
public final class LogoExportLauncher {
    private LogoExportLauncher() {}

    /**
     * @param args none
     */
    public static void main(String[] args) throws Exception {
        Path logo = Path.of("docs/assets/logo.svg");
        export(logo, "common/src/main/resources/logo.png", 256);
        Path small = Path.of("docs/assets/logo-small.svg");
        // The mod list draws the icon at 24 GUI pixels, which is 96 screen pixels at GUI scale 4
        export(small, "common/src/main/resources/icon.png", 96);
        export(small, "docs/assets/favicon.png", 32);
        // The CurseForge avatar is uploaded by hand, so it is written under the ignored build folder
        export(logo, "build/logo/avatar-400.png", 400);
    }

    private static void export(Path svg, String png, int size) throws Exception {
        LogoExport.export(svg, Path.of(png), size);
        System.out.println("Wrote " + png + " (" + size + " px)");
    }
}
