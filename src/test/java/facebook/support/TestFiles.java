package facebook.support;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

public final class TestFiles {

    private TestFiles() {
    }

    public static byte[] png(int width, int height) {
        return image("png", width, height);
    }

    public static byte[] image(String format, int width, int height) {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        try {
            ImageIO.write(new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), format, output);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        return output.toByteArray();
    }
}
