import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Run from the project root with java cosmeticos/capes/Skull.java. */
class Skull {
    static final String[] SKULL = {
        "    abbbbbba    ",
        "  abccddddccba  ",
        " abcddeeeeddcba ",
        " bcddeeddddddcb ",
        "acdddcbbbbcddcca",
        "bcdcba bbc abccb",
        "bccb   ab   bccb",
        "bccb   ab   bccb",
        "accbbaacdaabbcca",
        " abcccd  dcccba ",
        "  aabcc  ccbaa  ",
        "    bccccccb    ",
        "    bc bc cb    ",
        "    ab ab ba    "
    };
    static final int[] BONE = {0x756e72,0xaaa5a4,0xd4cfc6,0xede6da,0xfffaf1};
    static final int[] FOLDS = {-6,-3,1,6,4,1,-2,3,5,-3};

    static int pixel(int x, int y) {
        if (x >= 2 && x < 18 && y >= 8 && y < 22) {
            char c = SKULL[y-8].charAt(x-2);
            if (c != ' ') return BONE[c-'a'];
            if (x >= 5 && x < 15) return 0x09080b;
        }
        int edge = Math.min(x,19-x);
        int v = FOLDS[edge] + (y/4) + (x*13+y*7+x*y)%5 - 3;
        if (y < 8 && Math.abs(edge-y) < 2) v += 9;
        if (y > 21 && edge > 1 && edge < 9) v += (y-21)/2;
        return (26+v)<<16 | (15+v)<<8 | (20+v);
    }

    public static void main(String[] args) throws Exception {
        // Vanilla UVs: two 10x16 panels, one-pixel seams, 64x32 atlas.
        BufferedImage atlas = new BufferedImage(1024,512,BufferedImage.TYPE_INT_ARGB);
        for (int y=0; y<288; y++) for (int x=0; x<352; x++) {
            int u = (x%176-16)/8, v = (y-16)/8;
            int rgb = x%176 < 16 || y < 16 || y >= 272 ? 0x160f14 : pixel(u,v);
            atlas.setRGB(x,y,0xff000000 | rgb);
        }
        ImageIO.write(atlas,"png",new File("src/main/resources/assets/pitufosclient/textures/gui/skull_dark.png"));
    }
}
