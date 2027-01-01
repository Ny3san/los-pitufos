import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** The BI3L Skull (Dark) cape, every pixel as the reference has it. Run from the project root with java cosmeticos/capes/Skull.java. */
class Skull {
    /** Gray of each pixel, seen from behind. */
    static final String[] CAPE = {
        "24 2b 1e 19 19 19 19 1e 2b 24",
        "24 24 36 23 24 24 24 36 22 24",
        "21 21 2c 43 36 36 43 2c 21 21",
        "21 29 1e 24 2b 2b 24 1e 2c 21",
        "24 3a 28 b8 d2 d7 b8 25 39 24",
        "24 27 a9 d2 a8 be c6 b8 27 1e",
        "2b 20 a9 9a 1c 1c a0 1c 22 1e",
        "22 27 7f 9a a8 9e 1c a4 27 1e",
        "1e 2d 25 28 8c 7d 8c 7d 22 1c",
        "1c 22 2f 22 7c 21 7d 25 25 1c",
        "1c 23 32 30 23 33 23 32 35 1c",
        "1c 2a 3d 33 23 36 40 35 29 1e",
        "1e 2e 44 37 32 3e 47 3b 29 1e",
        "1e 3a 4a 40 38 44 4a 40 32 21",
        "22 33 40 3c 33 3d 40 3f 32 22",
        "22 40 40 40 35 3e 3d 3e 38 22"
    };
    /** The pixels are this big in the file, which the menu also shows larger than they are. */
    static final int SCALE = 16;

    public static void main(String[] args) throws Exception {
        // Vanilla UVs: two 10x16 panels with one-pixel seams in a 64x32 atlas. A seam goes on with the pixel beside it.
        BufferedImage atlas = new BufferedImage(64 * SCALE, 32 * SCALE, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 17 * SCALE; y++) for (int x = 0; x < 22 * SCALE; x++) {
            int column = Math.clamp(x / SCALE % 11 - 1, 0, 9), row = Math.max(0, y / SCALE - 1);
            atlas.setRGB(x, y, 0xFF000000 | Integer.parseInt(CAPE[row].split(" ")[column], 16) * 0x010101);
        }
        ImageIO.write(atlas, "png", new File("src/main/resources/assets/pitufosclient/textures/gui/skull_dark.png"));
    }
}
