package za.co.neroland.neroeconomy.company;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Whole shares out of what each founder paid in. Pure; the parts always add up to {@code shares}. */
public final class ShareSplit {
    private ShareSplit() { }

    /** Largest remainder; a tie goes to whoever paid in first. Nobody who paid gets less than one share. */
    public static Map<UUID, Integer> split(Map<UUID, Long> paid, int shares) {
        long total = 0L;
        for (long amount : paid.values()) total = Math.addExact(total, Math.max(0L, amount));
        Map<UUID, Integer> out = new LinkedHashMap<>();
        if (total <= 0L) return out;
        record Rest(UUID who, double left, int order) { }
        List<Rest> rests = new ArrayList<>();
        int given = 0;
        for (Map.Entry<UUID, Long> entry : paid.entrySet()) {
            if (entry.getValue() <= 0L) continue;
            java.math.BigInteger exact = java.math.BigInteger.valueOf(entry.getValue())
                    .multiply(java.math.BigInteger.valueOf(shares));
            java.math.BigInteger[] parts = exact.divideAndRemainder(java.math.BigInteger.valueOf(total));
            int whole = Math.max(1, parts[0].intValueExact());
            out.put(entry.getKey(), whole);
            given += whole;
            rests.add(new Rest(entry.getKey(), parts[0].signum() == 0 ? -1D : parts[1].doubleValue(), rests.size()));
        }
        rests.sort(Comparator.comparingDouble(Rest::left).reversed().thenComparingInt(Rest::order));
        for (int i = 0; given < shares; i = (i + 1) % rests.size(), given++) out.merge(rests.get(i).who(), 1, Integer::sum);
        while (given > shares) {
            UUID most = out.entrySet().stream().max(Map.Entry.comparingByValue()).orElseThrow().getKey();
            out.merge(most, -1, Integer::sum);
            given--;
        }
        return out;
    }
}
