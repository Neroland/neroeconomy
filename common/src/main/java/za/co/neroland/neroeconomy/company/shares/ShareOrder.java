package za.co.neroland.neroeconomy.company.shares;

import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * An open order for a company's shares. A buy order's credits are in escrow; a sell order's shares stay with
 * their holder, who just cannot offer them twice.
 *
 * @param id      goes up with every order, so the lower one is the older one
 * @param account who placed it: a player, or the company itself (new shares, or a buy-back)
 * @param buy     whether it wants shares
 * @param shares  how many are left
 * @param price   whole credits a share
 * @param at      when it was placed
 */
public record ShareOrder(long id, UUID account, boolean buy, int shares, long price, long at) {
    static final Codec<UUID> UUIDS = Codec.STRING.xmap(UUID::fromString, UUID::toString);
    static final Codec<ShareOrder> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.LONG.fieldOf("id").forGetter(ShareOrder::id),
            UUIDS.fieldOf("account").forGetter(ShareOrder::account),
            Codec.BOOL.fieldOf("buy").forGetter(ShareOrder::buy),
            Codec.INT.fieldOf("shares").forGetter(ShareOrder::shares),
            Codec.LONG.fieldOf("price").forGetter(ShareOrder::price),
            Codec.LONG.fieldOf("at").forGetter(ShareOrder::at)).apply(i, ShareOrder::new));

    ShareOrder less(int filled) { return new ShareOrder(id, account, buy, shares - filled, price, at); }

    /** What a buy order holds in escrow. */
    long escrow() { return buy ? shares * price : 0L; }

    public long endsAt() { return at + ShareRules.ORDER_DAYS * ShareMarket.DAY; }

    boolean valid() {
        return shares > 0 && shares <= ShareRules.MOST_SHARES && price > 0L && price <= ShareRules.MOST_PRICE;
    }
}
