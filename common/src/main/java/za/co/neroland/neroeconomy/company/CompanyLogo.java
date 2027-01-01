package za.co.neroland.neroeconomy.company;

/** A company's logo: one of the fixed symbols in one of the sixteen dye colours on another. */
public record CompanyLogo(int symbol, int colour, int back) {
    public static final int SYMBOLS = 16;
    public static final int COLOURS = 16;
    public static final CompanyLogo DEFAULT = new CompanyLogo(0, 0, 11);

    public CompanyLogo {
        symbol = Math.floorMod(symbol, SYMBOLS);
        colour = Math.floorMod(colour, COLOURS);
        back = Math.floorMod(back, COLOURS);
    }

    public int packed() { return symbol | colour << 8 | back << 16; }

    public static CompanyLogo unpack(int packed) {
        return new CompanyLogo(packed & 0xFF, packed >> 8 & 0xFF, packed >> 16 & 0xFF);
    }
}
