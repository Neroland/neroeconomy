package za.co.neroland.neroeconomy.link;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/**
 * The optional {@code listing} parameter of the {@code orders} section (0.11.0, used by the "My shops" map card):
 * only a listing id narrows the {@code shops} rows; anything else means "every row", as before the parameter.
 */
class OrdersListingFilterTest {

    static final String ID = "10000000-0000-4000-8000-00000000000a";

    @Test
    void onlyAListingIdNarrows() {
        assertEquals(ID, LinkReads.listingFilter(ID));
        assertEquals(ID, LinkReads.listingFilter(" " + ID.toUpperCase(java.util.Locale.ROOT) + " "));
        assertEquals("", LinkReads.listingFilter(null));
        assertEquals("", LinkReads.listingFilter(""));
        assertEquals("", LinkReads.listingFilter("minecraft:overworld|123"));
        assertEquals("", LinkReads.listingFilter("1-2-3-4-5"), "a non-canonical UUID is not a listing id");
        assertEquals("", LinkReads.listingFilter(ID + ID));
    }
}
