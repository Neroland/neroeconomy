package za.co.neroland.neroeconomy.economy;

/**
 * Auditable reasons for a balance mutation. Constants are only ever appended: saved rows are parsed
 * by name, so an existing one is never renamed, removed or reordered.
 *
 * <p>Only four reasons create credits ({@link #mints()}) and only two destroy them
 * ({@link #burns()}); the ledger refuses to mint or burn under any other reason. Everything else is
 * a transfer between two accounts.
 */
public enum TransactionType {
    STARTING_BALANCE,
    DEPOSIT,
    WITHDRAWAL,
    PLAYER_PAYMENT,
    ADMIN_GRANT,
    ADMIN_TAKE,
    ADMIN_SET,
    SHOP_PURCHASE,
    MARKET_PURCHASE,
    MARKET_ESCROW,
    ESCROW_REFUND,
    MARKET_PAYOUT,
    CONTRACT_PAYOUT,
    BOUNTY_PAYOUT,
    AUCTION_BID,
    AUCTION_PAYOUT,
    CREDIT_CHIP_REDEMPTION,
    /** The Reserve's initial fill and its daily top-up. */
    RESERVE_MINT,
    /** The one-time restoration of escrow that an older version had written off the ledger. */
    MIGRATION,
    /** An erased account's balance and escrow moving to the Reserve. */
    ERASURE_SWEEP,
    FEE_MARKET,
    FEE_LISTING,
    FEE_AUCTION,
    FEE_EXCHANGE,
    TRADE_TAX,
    /** The Reserve's side of a price modifier: a discount it pays, or a surcharge it receives. */
    PRICE_ADJUSTMENT,
    /** A deposit another mod made without a reason of its own; paid by the Reserve. */
    SIBLING_PAYOUT,
    /** A withdrawal another mod made without a reason of its own; paid to the Reserve. */
    SIBLING_CHARGE,
    /** The principal of a share or index purchase, moving into the exchange account. */
    SHARE_BUY,
    /** Principal coming back out of the exchange account when shares or index units are sold. */
    SHARE_SELL,
    /** What a sale fetched above what the units cost; paid by the Reserve within the exchange budget. */
    CAPITAL_GAIN,
    /** What a sale fetched below what the units cost; moves from the exchange account to the Reserve. */
    CAPITAL_LOSS,
    /** A day's dividend on steady shares; paid by the Reserve within the exchange budget. */
    DIVIDEND,
    /** The principal of a Savings Bond, moving into the exchange account. */
    BOND_BUY,
    /** A Savings Bond's principal coming back, at maturity or when it is cashed in early. */
    BOND_REDEEM,
    /** A Savings Bond's interest, paid out of the exchange account at maturity. */
    BOND_INTEREST,
    /** A Savings Bond's interest set aside when it is bought: Reserve to exchange account, within the exchange budget. */
    BOND_INTEREST_RESERVED,
    /** Interest set aside for a bond that was cashed in early, going back to the Reserve. */
    BOND_INTEREST_RELEASED,
    /** A Merchant House's working capital topped up from the Reserve, within the NPC budget. */
    HOUSE_FUNDING,
    /** What a Merchant House holds above its working capital, swept back to the Reserve. */
    HOUSE_SWEEP,
    /** The fee another mod's player-to-player transfer takes, from the payer to the Reserve. */
    SIBLING_FEE,
    /** A player paying into another mod's account (a faction treasury, say). */
    FOREIGN_DEPOSIT,
    /** Another mod's account paying a player. */
    FOREIGN_WITHDRAWAL,
    /** The fee for founding a company, from the founder to the Reserve. */
    COMPANY_FEE,
    /** A founder's capital, or a gift from the staff, paid into a company's account. */
    COMPANY_CAPITAL,
    /** A company's wage or job pay going to one of its staff. */
    COMPANY_WAGE,
    /** One shareholder's part of a profit share, or of what a closing company pays out. */
    COMPANY_PROFIT_SHARE,
    /** Credits set aside for an order of shares in a player company. */
    COMPANY_SHARE_ESCROW,
    /** What such an order did not need, paid back. */
    COMPANY_SHARE_REFUND,
    /** Shares in a player company, sold by one player to another. */
    COMPANY_SHARE_TRADE,
    /** New shares of a player company, sold by the company. */
    COMPANY_SHARE_ISSUE,
    /** Shares a player company bought back from a holder. */
    COMPANY_SHARE_BUYBACK;

    /** Whether this moves credits between a company and its shareholders: no income and no cost in its books. */
    public boolean companyShares() { return ordinal() >= COMPANY_SHARE_ESCROW.ordinal() && ordinal() <= COMPANY_SHARE_BUYBACK.ordinal(); }

    /** Whether this reason may create credits. */
    public boolean mints() {
        return this == RESERVE_MINT || this == MIGRATION || this == ADMIN_GRANT || this == ADMIN_SET;
    }

    /** Whether this reason may destroy credits. */
    public boolean burns() {
        return this == ADMIN_TAKE || this == ADMIN_SET;
    }
}
