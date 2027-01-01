package za.co.neroland.neroeconomy.company;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * One day of a company's books, sums only. {@code income} is what came in from trade, {@code wages} wages and
 * job pay, {@code costs} everything else that went out for trade (less what came back), {@code shared} the
 * profit share. Capital paid in is not income and appears in none of them.
 */
public record BookDay(long day, long income, long wages, long costs, long shared) {
    public static final Codec<BookDay> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.LONG.fieldOf("day").forGetter(BookDay::day),
            Codec.LONG.optionalFieldOf("income", 0L).forGetter(BookDay::income),
            Codec.LONG.optionalFieldOf("wages", 0L).forGetter(BookDay::wages),
            Codec.LONG.optionalFieldOf("costs", 0L).forGetter(BookDay::costs),
            Codec.LONG.optionalFieldOf("shared", 0L).forGetter(BookDay::shared)).apply(instance, BookDay::new));

    public long profit() { return income - wages - costs; }

    public BookDay plus(long moreIncome, long moreWages, long moreCosts, long moreShared) {
        return new BookDay(day, income + moreIncome, wages + moreWages, costs + moreCosts, shared + moreShared);
    }
}
