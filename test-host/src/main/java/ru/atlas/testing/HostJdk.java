package ru.atlas.testing;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;

/** Desktop APIs for the unit-test JVM, outside the Android compiler's system modules. */
public final class HostJdk {
    private HostJdk() {}

    public static int compile(String... args) {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) throw new IllegalStateException("Run tests with a full JDK");
        return compiler.run(null, null, null, args);
    }

    /** Returns the selected pixel of each frame, preserving the number and order of frames. */
    public static int[] gifPixels(byte[] gif, int x, int y) throws IOException {
        ImageReader reader = ImageIO.getImageReadersByFormatName("gif").next();
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(gif))) {
            reader.setInput(in);
            int[] pixels = new int[reader.getNumImages(true)];
            for (int i = 0; i < pixels.length; i++) {
                pixels[i] = reader.read(i).getRGB(x, y);
            }
            return pixels;
        } finally {
            reader.dispose();
        }
    }
}
