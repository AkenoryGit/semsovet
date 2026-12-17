import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import static java.lang.Math.*;

/**
 * Упаковка каналов для VehicleArt. Вход — две сетки 2×3 с синими кузовами
 * (ячейка 512 px), family_art.png и каталог ресурсов Compose.
 * Запускается при смене иллюстраций, не входит в сборку приложения.
 */
class PackVehicles {
    static int channel(double n) { return (int) round(max(0, min(255, n))); }

    static void pack(BufferedImage source, int x0, int y0, int w, int h,
                     String body, String output) throws Exception {
        boolean golf = body.equals("golf");
        var data = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
            int argb = source.getRGB(x0 + x, y0 + y);
            int alpha = argb >>> 24;
            if (!golf && alpha < 255) alpha = channel((alpha - 94) * 255.0 / 161);
            if (alpha == 0) continue;
            int r = argb >> 16 & 255, g = argb >> 8 & 255, b = argb & 255;
            // Металлик отражает нейтральный свет. Изолируем синий пигмент,
            // сохраняя белые блики, фактуру покрышек и красные фонари.
            double saturation = b - min(r, g);
            double chroma = max(0, saturation - (golf ? 6 : 12));
            if (golf) {
                // На исходном Golf тёмный лак. У дверей слабее насыщенность,
                // а в лобовом стекле отражается небо.
                if (y < 102 && y > 40 && x + y > 205 && x + y < 303) chroma = 0;
                else if (x > 267 && y > 142 - x * .1 && y < 308 - x * .3 && b > 24)
                    chroma = min(32, max(chroma, (saturation - 3) * 4.2));
            }
            double neutral = (r + 2.0 * g + b) / 4;
            double painted = min(1, chroma / (golf ? 12 : 54));
            double base = neutral + (min(r, g) + max(0, max(r, g) - min(r, g) - 25) * .75 - neutral) * painted;
            double mask = min(255 - base, (golf ? 193 : 190) * pow(chroma / (golf ? 45 : 210), golf ? .42 : .62) * painted);
            double warm = max(0, r - max(g, b) - 10);
            data.setRGB(x, y, alpha << 24 | channel(base - warm / 4) << 16 | channel(mask) << 8 | channel(warm));
        }
        ImageIO.write(data, "png", new File(output, "vehicle_" + body + ".png"));
    }

    public static void main(String[] args) throws Exception {
        String[] bodies = "sedan hatch wagon liftback coupe cabrio suv cross mpv pickup van bus".split(" ");
        int[] tops = {144, 148, 630, 640, 1145, 1145, 115, 135, 615, 615, 1100, 1100};
        int[] bottoms = {406, 415, 896, 896, 1395, 1395, 449, 435, 911, 911, 1455, 1455};
        for (int sheet = 0; sheet < 2; sheet++) {
            var input = ImageIO.read(new File(args[sheet]));
            for (int i = sheet * 6; i < sheet * 6 + 6; i++)
                pack(input, i % 2 * 512, tops[i], 512, bottoms[i] - tops[i], bodies[i], args[3]);
        }
        pack(ImageIO.read(new File(args[2])), 405, 900, 418, 277, "golf", args[3]);
    }
}
