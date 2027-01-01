package za.co.neroland.neroeconomy.company.shares;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * What the share market keeps about one company: before it is listed only how far it is, afterwards its founders,
 * prices and open orders. Changed by {@link ShareMarket} only. Players are in here as ids: customers until enough
 * of them are counted, founders, whoever has an open order, and, for the day only, today's trading
 * pairs and who was paid how much.
 */
final class Listing {
    /** Shares traded today between two accounts, whichever of them bought. */
    record Pair(UUID one, UUID two, int shares) {
        static final Codec<Pair> CODEC = RecordCodecBuilder.create(i -> i.group(
                ShareOrder.UUIDS.fieldOf("one").forGetter(Pair::one),
                ShareOrder.UUIDS.fieldOf("two").forGetter(Pair::two),
                Codec.INT.fieldOf("shares").forGetter(Pair::shares)).apply(i, Pair::new));

        boolean of(UUID a, UUID b) { return one.equals(a) && two.equals(b) || one.equals(b) && two.equals(a); }
    }

    final UUID company;
    long sales;
    /** Whether enough customers have been counted; their ids are gone from then on. */
    boolean met;
    final Set<UUID> customers = new LinkedHashSet<>();
    /** When it was listed; 0 = it is not. */
    long listedAt;
    final Set<UUID> founders = new LinkedHashSet<>();
    long last;
    long reference;
    /** The day {@link #pairs}, {@link #dayPay}, {@link #unpriced} and {@link #counted} count for. */
    long day;
    final List<Pair> pairs = new ArrayList<>();
    /** What each person was paid today, wages and jobs together. */
    final Map<UUID, Long> dayPay = new LinkedHashMap<>();
    /** Credits spent today on goods without a market price. */
    long unpriced;
    /** How much of {@link #unpriced} each purchase order still open may give back, by the order's id. */
    final Map<UUID, Long> counted = new LinkedHashMap<>();
    /** Counts this company's changes, so that an open page knows when to be built again. Not saved. */
    long revision;
    final List<ShareOrder> orders = new ArrayList<>();

    Listing(UUID company) { this.company = company; }

    boolean listed() { return listedAt > 0L; }

    /** Starts a new day: the price limit is measured from the last price of the day before. */
    boolean roll(long today) {
        if (!listed() || today == day) return false;
        day = today;
        reference = last;
        pairs.clear();
        dayPay.clear();
        unpriced = 0L;
        counted.clear();
        return true;
    }

    static final Codec<Listing> CODEC = RecordCodecBuilder.create(i -> i.group(
            ShareOrder.UUIDS.fieldOf("company").forGetter(l -> l.company),
            Codec.LONG.optionalFieldOf("sales", 0L).forGetter(l -> l.sales),
            Codec.BOOL.optionalFieldOf("met", false).forGetter(l -> l.met),
            ShareOrder.UUIDS.listOf().optionalFieldOf("customers", List.of()).forGetter(l -> List.copyOf(l.customers)),
            Codec.LONG.optionalFieldOf("listed_at", 0L).forGetter(l -> l.listedAt),
            ShareOrder.UUIDS.listOf().optionalFieldOf("founders", List.of()).forGetter(l -> List.copyOf(l.founders)),
            Codec.LONG.optionalFieldOf("last", 0L).forGetter(l -> l.last),
            Codec.LONG.optionalFieldOf("reference", 0L).forGetter(l -> l.reference),
            Codec.LONG.optionalFieldOf("day", 0L).forGetter(l -> l.day),
            Pair.CODEC.listOf().optionalFieldOf("pairs", List.of()).forGetter(l -> List.copyOf(l.pairs)),
            Codec.unboundedMap(ShareOrder.UUIDS, Codec.LONG).optionalFieldOf("day_pay", Map.of())
                    .forGetter(l -> Map.copyOf(l.dayPay)),
            Codec.LONG.optionalFieldOf("unpriced", 0L).forGetter(l -> l.unpriced),
            Codec.unboundedMap(ShareOrder.UUIDS, Codec.LONG).optionalFieldOf("counted", Map.of())
                    .forGetter(l -> Map.copyOf(l.counted)),
            ShareOrder.CODEC.listOf().optionalFieldOf("orders", List.of()).forGetter(l -> List.copyOf(l.orders)))
            .apply(i, Listing::load));

    private static Listing load(UUID company, long sales, boolean met, List<UUID> customers, long listedAt,
            List<UUID> founders, long last, long reference, long day, List<Pair> pairs, Map<UUID, Long> dayPay,
            long unpriced, Map<UUID, Long> counted, List<ShareOrder> orders) {
        Listing row = new Listing(company);
        row.sales = Math.max(0L, sales);
        row.met = met;
        row.customers.addAll(customers);
        row.listedAt = listedAt;
        row.founders.addAll(founders);
        long least = listedAt > 0L ? 1L : 0L;
        row.last = Math.max(least, last);
        row.reference = Math.max(least, reference);
        row.day = day;
        row.pairs.addAll(pairs);
        row.dayPay.putAll(dayPay);
        row.unpriced = Math.max(0L, unpriced);
        row.counted.putAll(counted);
        for (ShareOrder order : orders) if (order.valid()) row.orders.add(order);
        return row;
    }
}
