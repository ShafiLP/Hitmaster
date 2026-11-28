package hitmaster.services;

import java.util.Random;

import javafx.scene.paint.Color;

public enum CardColor {
    
    ROSA(0, Color.rgb(255, 209, 220)),
    PINK(1, Color.rgb(255, 144, 170)),
    BLUE(2, Color.rgb(174, 198, 255)),
    GREEN(3, Color.rgb(191, 255, 191)),
    YELLOW(4, Color.rgb(255, 255, 158)),
    PURPLE(5, Color.rgb(220, 208, 255)),
    ORANGE(6, Color.rgb(255, 223, 186)),
    STANDARD(7, Color.rgb(255, 255, 255));

    private final int idx;
    private final Color color;

    CardColor(int idx, Color color) {
        this.idx = idx;
        this.color = color;
    }

    public int getIdx() {
        return idx;
    }

    public Color getColor() {
        return color;
    }

    /**
     * Gets a matching color to a index and returns it.
     * If no color matches the index, the standard value (last value) will be returned.
     * @param idx Index of color.
     * @return Color that matches idx.
     */
    public static CardColor getByIdx(int idx) {
        try {
            return CardColor.values()[idx];
        }
        catch (Exception e) {
            return CardColor.values()[CardColor.values().length];
        }
    }

    /**
     * Gets a random value from this enum and returns it.
     * The standard value (last value) gets excluded.
     * @return Random CardColor value.
     */
    public static CardColor getRandom() {
        int random = new Random().nextInt(CardColor.values().length - 1);
        return CardColor.values()[random];
    }
}
