package za.co.neroland.neroeconomy.company;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;

import za.co.neroland.neroeconomy.api.AccountId;
import za.co.neroland.neroeconomy.api.CompanyAccountId;
import za.co.neroland.neroeconomy.api.PlayerAccountId;
import za.co.neroland.neroeconomy.api.SystemAccountId;
import za.co.neroland.neroeconomy.company.shares.ShareMarket;
import za.co.neroland.neroeconomy.economy.EconomyHealth;
import za.co.neroland.neroeconomy.economy.EconomySavedData;
import za.co.neroland.neroeconomy.economy.EconomySection;
import za.co.neroland.neroeconomy.economy.LedgerPlan;
import za.co.neroland.neroeconomy.economy.LedgerResult;
import za.co.neroland.neroeconomy.economy.TransactionType;
import za.co.neroland.neroeconomy.sibling.MilestoneSection.Milestone;

/**
 * Every player company of the server. All decisions about a company are made here: who may do what, what a
 * founding or a profit share costs, who is owed a wage. Nothing is minted and nothing comes from the Reserve;
 * a company pays only what is in its account.
 *
 * <p>The one player-keyed store of the company feature: see {@link #forgetPlayer} and {@link #exportFor}.
 */
public final class CompanySection extends EconomySection {
    public static final Codec<CompanySection> CODEC = Company.CODEC.listOf().fieldOf("companies").codec()
            .xmap(CompanySection::fromRows, CompanySection::rows);

    /** Ends what a company has standing elsewhere: orders, rules, shops, jobs and its vault. Goods go to {@code heir}. */
    @FunctionalInterface
    public interface WindUp {
        void run(Company company, UUID heir);
    }

    /** A founding that worked, or why it did not. */
    public record Founded(CompanyResult result, Company company) { }

    /**
     * An open vote as its shareholders see it: what it is about, the votes cast so far by weight, and whether the
     * viewer has voted ({@code mine} is null when not). Who voted how is never told. {@code id} says which vote it
     * is, so that an answer never counts for another one.
     */
    public record VoteView(long id, Company.VoteKind kind, UUID candidate, int shares, long price, long endsAt, long yes,
            long no, Boolean mine) { }

    private final Map<UUID, Company> companies = new LinkedHashMap<>();
    private long revision;

    public CompanySection() { }

    // --- reading -----------------------------------------------------------------------------

    public synchronized Company get(UUID id) { return id == null ? null : companies.get(id); }
    public synchronized List<Company> all() { return List.copyOf(companies.values()); }
    /** Goes up with every change, so an open screen knows when to build itself again. */
    public synchronized long revision() { return revision; }
    /** The same for one company only; -1 for one that does not exist. */
    public synchronized long revision(UUID company) {
        Company one = get(company);
        return one == null ? -1L : one.revision;
    }
    @Override public synchronized boolean isEmpty() { return companies.isEmpty(); }

    /** The companies {@code player} is on the staff of, the owned one first. */
    public synchronized List<Company> worksFor(UUID player) {
        List<Company> out = new ArrayList<>();
        for (Company one : companies.values()) if (one.role(player) != null) out.add(one);
        out.sort(Comparator.comparing((Company one) -> one.role(player) == CompanyRole.OWNER ? 0 : 1));
        return out;
    }

    /** The companies {@code player} holds shares of without being on the staff. */
    public synchronized List<Company> sharesOnly(UUID player) {
        List<Company> out = new ArrayList<>();
        for (Company one : companies.values()) if (one.shares(player) > 0 && one.role(player) == null) out.add(one);
        return out;
    }

    /** The companies that have invited {@code player}, with the invitation still open at {@code now}. */
    public synchronized List<Company> invitesOf(UUID player, long now) {
        List<Company> out = new ArrayList<>();
        for (Company one : companies.values()) if (invite(one, player, now) != null) out.add(one);
        return out;
    }

    /** Whether {@code player} may do {@code what} for the company with this id. */
    public synchronized boolean may(UUID company, UUID player, CompanyPermission what) {
        Company one = get(company);
        return one != null && one.may(player, what);
    }

    /** What is in the company's account. */
    public long balance(Company company) {
        EconomySavedData ledger = ledger();
        return ledger == null ? 0L : ledger.balance(company.account());
    }

    /** What the company may spend: its account less the wages it still owes. */
    public synchronized long free(Company company) { return Math.max(0L, balance(company) - company.owedTotal()); }

    // --- founding ----------------------------------------------------------------------------

    /** Founds a company: the fee goes to the Reserve and {@code capital} into the new account. */
    public synchronized Founded found(UUID founder, String rawName, CompanyLogo logo, long capital, CompanyRules rules,
            UUID random, long now) {
        if (!rules.enabled()) return no(CompanyResult.DISABLED);
        String name = CompanyNames.clean(rawName, rules.blockedWords());
        if (name == null) return no(CompanyResult.BAD_NAME);
        if (nameTaken(name, null)) return no(CompanyResult.NAME_TAKEN);
        if (capital < rules.minCapital()) return no(CompanyResult.TOO_LITTLE_CAPITAL);
        if (owned(founder) >= rules.mostOwned()) return no(CompanyResult.OWNS_ENOUGH);
        if (worksFor(founder).size() >= rules.mostWorked()) return no(CompanyResult.WORKS_ENOUGH);
        if (spendable(founder) < saturated(capital, rules.foundingFee())) return no(CompanyResult.NO_CREDITS);
        Company company = new Company(CompanyAccountId.idFrom(random), name, logo, now);
        // Player-facing on purpose: starting credits that have not vested found no company.
        LedgerPlan.Builder plan = LedgerPlan.builder().movePlayerFacing(account(founder), company.account(), capital,
                TransactionType.COMPANY_CAPITAL);
        if (rules.foundingFee() > 0L)
            plan.movePlayerFacing(account(founder), SystemAccountId.RESERVE, rules.foundingFee(), TransactionType.COMPANY_FEE);
        LedgerResult paid = owner().execute(plan.build());
        if (!paid.ok()) return no(CompanyResult.NO_CREDITS);
        company.staff.put(founder, new Company.Staff(CompanyRole.OWNER, 0L));
        company.paidIn.put(founder, capital);
        company.shares.put(founder, CompanyRules.SHARES);
        companies.put(company.id, company);
        changed(company);
        reached(founder, Milestone.COMPANY_FOUNDED);
        return new Founded(CompanyResult.OK, company);
    }

    /** A record for quests and trophies; the section itself passes over whoever is no player. */
    private void reached(UUID player, Milestone milestone) { owner().milestones().earn(player, milestone); }

    private static Founded no(CompanyResult why) { return new Founded(why, null); }

    private boolean nameTaken(String name, Company except) {
        for (Company one : companies.values())
            if (one != except && CompanyNames.key(one.name).equals(CompanyNames.key(name))) return true;
        return false;
    }

    private int owned(UUID player) {
        int count = 0;
        for (Company one : companies.values()) if (one.role(player) == CompanyRole.OWNER) count++;
        return count;
    }

    // --- staff -------------------------------------------------------------------------------

    private static Company.Invite invite(Company company, UUID player, long now) {
        for (Company.Invite one : company.invites)
            if (one.player().equals(player) && now < one.at() + CompanyRules.INVITE_DAYS * CompanyRules.DAY) return one;
        return null;
    }

    public synchronized Company.Invite inviteOf(UUID company, UUID player, long now) {
        Company one = get(company);
        return one == null ? null : invite(one, player, now);
    }

    /**
     * Invites a player: as a worker or manager, as a co-founder who pays in, or, with {@link CompanyRole#OWNER},
     * someone already on the staff to take the company over. Nothing happens until they accept.
     */
    public synchronized CompanyResult invite(UUID company, UUID by, UUID player, CompanyRole role, boolean founder,
            CompanyRules rules, long now) {
        Company one = get(company);
        if (!rules.enabled()) return CompanyResult.DISABLED;
        if (one == null) return CompanyResult.NO_COMPANY;
        boolean plain = role == CompanyRole.WORKER && !founder;
        if (!one.may(by, plain ? CompanyPermission.HIRE_WORKER : CompanyPermission.OWN)) return CompanyResult.NOT_ALLOWED;
        // An invitation the owner sent is not a manager's to replace.
        if (!one.may(by, CompanyPermission.OWN) && ownersInvite(invite(one, player, now))) return CompanyResult.NOT_ALLOWED;
        boolean staff = one.role(player) != null;
        if (role == CompanyRole.OWNER) {
            if (!staff || player.equals(by)) return CompanyResult.NOT_ALLOWED;
            if (listed(one)) return CompanyResult.NEEDS_VOTE;
        } else {
            if (staff) return CompanyResult.ALREADY_STAFF;
            if (one.staff.size() >= rules.mostStaff()) return CompanyResult.STAFF_FULL;
        }
        if (founder && !founding(one, now)) return CompanyResult.FOUNDING_OVER;
        one.invites.removeIf(old -> old.player().equals(player) || now >= old.at() + CompanyRules.INVITE_DAYS * CompanyRules.DAY);
        if (one.invites.size() >= CompanyRules.MOST_INVITES) return CompanyResult.TOO_MUCH;
        one.invites.add(new Company.Invite(player, role, founder, now));
        changed(one);
        return CompanyResult.OK;
    }

    /** Whether only the owner can have sent this: to a manager's or co-founder's place, or to take the company over. */
    private static boolean ownersInvite(Company.Invite open) {
        return open != null && (open.role() != CompanyRole.WORKER || open.founder());
    }

    public synchronized CompanyResult withdrawInvite(UUID company, UUID by, UUID player) {
        Company one = get(company);
        if (one == null) return CompanyResult.NO_COMPANY;
        if (!one.may(by, CompanyPermission.HIRE_WORKER)) return CompanyResult.NOT_ALLOWED;
        if (!one.may(by, CompanyPermission.OWN)
                && one.invites.stream().anyMatch(old -> old.player().equals(player) && ownersInvite(old)))
            return CompanyResult.NOT_ALLOWED;
        if (one.invites.removeIf(old -> old.player().equals(player))) changed(one);
        return CompanyResult.OK;
    }

    public synchronized CompanyResult decline(UUID company, UUID player) {
        Company one = get(company);
        if (one == null) return CompanyResult.NO_COMPANY;
        if (!one.invites.removeIf(old -> old.player().equals(player))) return CompanyResult.NO_INVITE;
        changed(one);
        return CompanyResult.OK;
    }

    /** Accepts an open invitation. {@code capital} is what a co-founder pays in, and is not read for anybody else. */
    public synchronized CompanyResult accept(UUID company, UUID player, long capital, CompanyRules rules, long now) {
        Company one = get(company);
        if (!rules.enabled()) return CompanyResult.DISABLED;
        if (one == null) return CompanyResult.NO_COMPANY;
        Company.Invite open = invite(one, player, now);
        if (open == null) return CompanyResult.NO_INVITE;
        if (open.role() == CompanyRole.OWNER) {
            if (one.role(player) == null) return CompanyResult.NO_INVITE;
            if (listed(one)) return CompanyResult.NEEDS_VOTE;
            if (owned(player) >= rules.mostOwned()) return CompanyResult.OWNS_ENOUGH;
            handOver(one, player, now);
        } else {
            if (one.staff.size() >= rules.mostStaff()) return CompanyResult.STAFF_FULL;
            if (worksFor(player).size() >= rules.mostWorked()) return CompanyResult.WORKS_ENOUGH;
            if (open.founder()) {
                if (!founding(one, now)) return CompanyResult.FOUNDING_OVER;
                if (capital < 1L) return CompanyResult.TOO_LITTLE;
                if (spendable(player) < capital) return CompanyResult.NO_CREDITS;
                if (!owner().execute(LedgerPlan.builder().movePlayerFacing(account(player), one.account(), capital,
                        TransactionType.COMPANY_CAPITAL).build()).ok()) return CompanyResult.NO_CREDITS;
                one.paidIn.merge(player, capital, Math::addExact);
                one.shares.clear();
                one.shares.putAll(ShareSplit.split(one.paidIn, CompanyRules.SHARES));
            }
            Company.Staff place = new Company.Staff(open.role(), 0L);
            // Leaving and coming back starts no new day: not for a wage and not for the daily limits.
            Company.Staff before = one.left.remove(player);
            if (before != null) {
                place.day = before.day;
                place.seconds = before.seconds;
                place.items = before.items;
                place.spent = before.spent;
            }
            one.staff.put(player, place);
            if (market() != null) market().joined(one.id, player);
        }
        one.invites.remove(open);
        changed(one);
        return CompanyResult.OK;
    }

    /** Whether co-founders can still pay in: for a week, unless a profit share or an erasure came first. */
    public static boolean founding(Company company, long now) {
        return company.founding && now < company.foundedAt + CompanyRules.FOUNDING_DAYS * CompanyRules.DAY;
    }

    private static void handOver(Company company, UUID next, long now) {
        UUID old = company.owner();
        if (old != null) company.staff.get(old).role = CompanyRole.MANAGER;
        company.staff.computeIfAbsent(next, id -> new Company.Staff(CompanyRole.OWNER, 0L)).role = CompanyRole.OWNER;
        company.ownerSeen = now;
        company.vote = null;
        // Also any invitation the new owner still had to a smaller place: accepting it would leave nobody in charge.
        company.invites.removeIf(one -> one.role() == CompanyRole.OWNER || one.player().equals(next));
    }

    public synchronized CompanyResult setRole(UUID company, UUID by, UUID player, CompanyRole role) {
        Company one = get(company);
        if (one == null) return CompanyResult.NO_COMPANY;
        if (!one.may(by, CompanyPermission.OWN) || one.role(player) == null || one.role(player) == CompanyRole.OWNER
                || role == CompanyRole.OWNER) return CompanyResult.NOT_ALLOWED;
        one.staff.get(player).role = role;
        changed(one);
        return CompanyResult.OK;
    }

    public synchronized CompanyResult setWage(UUID company, UUID by, UUID player, long wage, CompanyRules rules) {
        Company one = get(company);
        if (one == null) return CompanyResult.NO_COMPANY;
        if (!one.may(by, CompanyPermission.OWN) || one.role(player) == null) return CompanyResult.NOT_ALLOWED;
        if (wage < 0L || wage > rules.wageCap()) return CompanyResult.TOO_MUCH;
        one.staff.get(player).wage = wage;
        changed(one);
        return CompanyResult.OK;
    }

    /** Sets what a worker may take out of the vault, and a manager spend, in one day. */
    public synchronized CompanyResult setLimits(UUID company, UUID by, int workerItems, long managerCredits) {
        Company one = get(company);
        if (one == null) return CompanyResult.NO_COMPANY;
        if (!one.may(by, CompanyPermission.OWN)) return CompanyResult.NOT_ALLOWED;
        if (workerItems < 0 || workerItems > 1_000_000 || managerCredits < 0L || managerCredits > 1_000_000_000L)
            return CompanyResult.TOO_MUCH;
        one.workerItems = workerItems;
        one.managerCredits = managerCredits;
        changed(one);
        return CompanyResult.OK;
    }

    /** Dismisses somebody, or leaves. Shares and wages owed stay theirs. An owner hands over or closes instead. */
    public synchronized CompanyResult remove(UUID company, UUID by, UUID player) {
        Company one = get(company);
        if (one == null) return CompanyResult.NO_COMPANY;
        CompanyRole role = one.role(player);
        if (role == null) return CompanyResult.NOT_ALLOWED;
        if (role == CompanyRole.OWNER) return CompanyResult.OWNER_MUST_HAND_OVER;
        if (!by.equals(player) && !one.may(by, role == CompanyRole.WORKER ? CompanyPermission.HIRE_WORKER : CompanyPermission.OWN))
            return CompanyResult.NOT_ALLOWED;
        one.left.put(player, one.staff.remove(player));
        one.invites.removeIf(old -> old.player().equals(player));
        if (one.vote != null && one.vote.names(player)) one.vote = null;
        changed(one);
        return CompanyResult.OK;
    }

    public synchronized CompanyResult rename(UUID company, UUID by, boolean operator, String raw, CompanyRules rules) {
        Company one = get(company);
        if (one == null) return CompanyResult.NO_COMPANY;
        if (!operator && !one.may(by, CompanyPermission.OWN)) return CompanyResult.NOT_ALLOWED;
        String name = CompanyNames.clean(raw, rules.blockedWords());
        if (name == null) return CompanyResult.BAD_NAME;
        if (nameTaken(name, one)) return CompanyResult.NAME_TAKEN;
        one.name = name;
        changed(one);
        return CompanyResult.OK;
    }

    public synchronized CompanyResult setLogo(UUID company, UUID by, CompanyLogo logo) {
        Company one = get(company);
        if (one == null) return CompanyResult.NO_COMPANY;
        if (!one.may(by, CompanyPermission.OWN)) return CompanyResult.NOT_ALLOWED;
        one.logo = logo;
        changed(one);
        return CompanyResult.OK;
    }

    // --- daily limits ------------------------------------------------------------------------

    /** How many items {@code player} may still take out of the company vault today. */
    public synchronized long itemsLeft(Company company, UUID player, long now) {
        Company.Staff one = company.staff.get(player);
        if (one == null) return 0L;
        if (one.role.atLeast(CompanyRole.MANAGER)) return Long.MAX_VALUE;
        one.on(day(now));
        return Math.max(0L, company.workerItems - one.items);
    }

    /** Goods a worker put back into the vault: they count against the day no more. */
    public synchronized void putBackItems(Company company, UUID player, int count, long now) {
        Company.Staff one = company.staff.get(player);
        if (one == null || count <= 0) return;
        one.on(day(now));
        one.items = Math.max(0, one.items - count);
        changed(company);
    }

    public synchronized void tookItems(Company company, UUID player, int count, long now) {
        Company.Staff one = company.staff.get(player);
        if (one == null || count <= 0) return;
        one.on(day(now));
        one.items += count;
        changed(company);
    }

    /** How many credits of the company's {@code player} may still commit today: never what is owed in wages. */
    public synchronized long creditsLeft(Company company, UUID player, long now) {
        Company.Staff one = company.staff.get(player);
        if (one == null || !one.role.atLeast(CompanyRole.MANAGER)) return 0L;
        return Math.min(free(company), dailyCreditsLeft(company, player, now));
    }

    /** What is left of a manager's daily limit, whatever the account holds; an owner has no limit, a worker no right. */
    public synchronized long dailyCreditsLeft(Company company, UUID player, long now) {
        Company.Staff one = company.staff.get(player);
        if (one == null || !one.role.atLeast(CompanyRole.MANAGER)) return 0L;
        if (one.role == CompanyRole.OWNER) return Long.MAX_VALUE;
        one.on(day(now));
        return Math.max(0L, company.managerCredits - one.spent);
    }

    public synchronized void spent(Company company, UUID player, long credits, long now) {
        Company.Staff one = company.staff.get(player);
        if (one == null || credits <= 0L) return;
        one.on(day(now));
        one.spent = saturated(one.spent, credits);
        changed(company);
    }

    // --- money -------------------------------------------------------------------------------

    /** A gift to the company from one of its staff. It buys no shares. */
    public synchronized CompanyResult payIn(UUID company, UUID player, long amount, CompanyRules rules) {
        Company one = get(company);
        if (!rules.enabled()) return CompanyResult.DISABLED;
        if (one == null) return CompanyResult.NO_COMPANY;
        if (one.role(player) == null) return CompanyResult.NOT_ALLOWED;
        if (amount < 1L) return CompanyResult.TOO_LITTLE;
        if (spendable(player) < amount || !owner().execute(LedgerPlan.builder().movePlayerFacing(account(player),
                one.account(), amount, TransactionType.COMPANY_CAPITAL).build()).ok()) return CompanyResult.NO_CREDITS;
        payOwed(one);
        changed(one);
        return CompanyResult.OK;
    }

    /** Divides {@code amount} over all shares at one rate; what does not divide evenly stays in the company. */
    public synchronized CompanyResult shareProfit(UUID company, UUID by, long amount, CompanyRules rules) {
        Company one = get(company);
        if (!rules.enabled()) return CompanyResult.DISABLED;
        if (one == null) return CompanyResult.NO_COMPANY;
        if (!one.may(by, CompanyPermission.OWN)) return CompanyResult.NOT_ALLOWED;
        payOwed(one);
        if (one.owedTotal() > 0L) return CompanyResult.WAGES_FIRST;
        int total = one.totalShares();
        if (total <= 0) return CompanyResult.NO_SHARES;
        if (amount < total) return CompanyResult.TOO_LITTLE;
        if (amount > balance(one)) return CompanyResult.NO_CREDITS;
        if (!payShares(one, amount / total)) return CompanyResult.FAILED;
        one.founding = false;
        changed(one);
        return CompanyResult.OK;
    }

    /**
     * Pays every holder, one payment each: the ledger reports a payment to other mods by its one payer and one
     * payee, so a single plan can never pay several players. The caller has checked that there is enough for all.
     * A holder whose payment is refused is skipped and their part stays in the company.
     */
    private boolean payShares(Company one, long rate) {
        boolean paid = false;
        for (Map.Entry<UUID, Integer> held : List.copyOf(one.shares.entrySet()))
            paid |= owner().execute(LedgerPlan.of(one.account(), account(held.getKey()),
                    Math.multiplyExact(rate, held.getValue()), TransactionType.COMPANY_PROFIT_SHARE)).ok();
        return paid;
    }

    /** Pays wages still owed, the longest owed first, as far as the account reaches. */
    private void payOwed(Company one) {
        for (UUID player : List.copyOf(one.owed.keySet())) {
            long pay = Math.min(one.owed(player), balance(one));
            if (pay <= 0L) return;
            if (!owner().execute(LedgerPlan.of(one.account(), account(player), pay, TransactionType.COMPANY_WAGE)).ok())
                continue;
            if (pay == one.owed(player)) one.owed.remove(player);
            else one.owed.put(player, one.owed(player) - pay);
            changed(one);
        }
    }

    /**
     * Keeps the books. The ledger calls this for every plan it has carried out, so no trade, wage or fee of a
     * company can be missed. A plan that touches no company costs one look at each leg.
     */
    public synchronized void onLedger(LedgerPlan plan, long now) {
        for (LedgerPlan.Leg leg : plan.legs()) {
            Company to = leg.to() instanceof CompanyAccountId id ? companies.get(id.id()) : null;
            Company from = leg.from() instanceof CompanyAccountId id ? companies.get(id.id()) : null;
            if (from != null && leg.to() instanceof PlayerAccountId paid) {
                if (leg.type() == TransactionType.COMPANY_WAGE) reached(paid.playerId(), Milestone.COMPANY_WAGE);
                if (leg.type() == TransactionType.COMPANY_PROFIT_SHARE) reached(paid.playerId(), Milestone.COMPANY_PROFIT);
            }
            // Credits for shares are neither income nor a cost of doing business.
            if (to == from || leg.type().companyShares()) continue;
            if (to != null && leg.type() != TransactionType.COMPANY_CAPITAL) {
                boolean back = leg.type() == TransactionType.ESCROW_REFUND;
                to.book(day(now), back ? 0L : leg.amount(), 0L, back ? -leg.amount() : 0L, 0L);
                changed(to);
            }
            if (from != null) {
                boolean wage = leg.type() == TransactionType.COMPANY_WAGE;
                boolean share = leg.type() == TransactionType.COMPANY_PROFIT_SHARE;
                from.book(day(now), 0L, wage ? leg.amount() : 0L, wage || share ? 0L : leg.amount(), share ? leg.amount() : 0L);
                changed(from);
            }
        }
    }

    // --- time --------------------------------------------------------------------------------

    /**
     * Called while the server runs, with who is online and how many seconds have passed since the last call:
     * counts time towards the day's wage, notes that an owner is there and pays what is owed.
     */
    public synchronized void online(Collection<UUID> players, int seconds, CompanyRules rules, long now) {
        if (companies.isEmpty()) return;
        for (Company one : companies.values()) {
            for (UUID player : players) {
                Company.Staff staff = one.staff.get(player);
                if (staff == null) continue;
                if (staff.role == CompanyRole.OWNER) {
                    // Also while companies are off: switching them on again must not find every owner long gone.
                    one.ownerSeen = now;
                    setDirty();
                    if (one.vote != null && one.vote.away) { one.vote = null; changed(one); }
                }
                if (!rules.enabled()) continue;
                staff.on(day(now));
                int before = staff.seconds;
                staff.seconds = before + seconds;
                int needed = CompanyRules.WAGE_MINUTES * 60;
                if (staff.wage > 0L && before < needed && staff.seconds >= needed) {
                    long wage = staff.wage;
                    if (market() != null) {
                        // A listed company pays nobody more than the daily limit, job pay included.
                        wage = Math.min(wage, market().spending().payLeft(one.id, player, now));
                        market().spending().paid(one.id, player, wage, now);
                    }
                    if (wage > 0L) one.owed.merge(player, wage, CompanySection::saturated);
                    changed(one);
                }
                setDirty();
            }
            if (rules.enabled() && !one.owed.isEmpty()) payOwed(one);
        }
    }

    /** The slow work, once a simulation step: old invitations and books, votes that end, owners gone for good. */
    public synchronized void housekeeping(CompanyRules rules, long now, WindUp windUp) {
        if (EconomyHealth.frozen()) return;
        // What is kept for one day only goes after that day, also while companies are switched off.
        if (market() != null) market().rollDays(now);
        for (Company one : companies.values())
            if (one.left.values().removeIf(gone -> gone.day < day(now))) changed(one);
        if (!rules.enabled()) return;
        for (Company one : List.copyOf(companies.values())) {
            if (one.invites.removeIf(old -> now >= old.at() + CompanyRules.INVITE_DAYS * CompanyRules.DAY)) changed(one);
            int days = one.books.size();
            one.trim(day(now));
            if (days != one.books.size()) changed(one);
            if (one.vote != null && now >= one.vote.endsAt && !votesPaused(one)
                    && endVote(one, rules, now, windUp)) continue;
            // Without an owner: one whose last person was erased while the economy stood still.
            if (one.owner() == null || now - one.ownerSeen >= CompanyRules.CLOSE_AFTER_DAYS * CompanyRules.DAY) finish(one, windUp);
        }
        if (market() != null) market().housekeeping(now);
    }

    /** Whether the owner has been away long enough for a vote. */
    public static boolean ownerAway(Company company, long now) {
        return now - company.ownerSeen >= CompanyRules.VOTE_AFTER_DAYS * CompanyRules.DAY;
    }

    /**
     * A manager or shareholder puts somebody on the staff forward as the new owner, once the owner has been away.
     * The owner of a listed company may do so at any time: for them it is the only way to hand over.
     */
    public synchronized CompanyResult callVote(UUID company, UUID by, UUID candidate, CompanyRules rules, long now) {
        Company one = get(company);
        if (!rules.enabled()) return CompanyResult.DISABLED;
        if (one == null) return CompanyResult.NO_COMPANY;
        if (votesPaused(one)) return CompanyResult.TRADING_OFF;
        CompanyRole role = one.role(by);
        if ((role == null || !role.atLeast(CompanyRole.MANAGER)) && one.shares(by) <= 0) return CompanyResult.NOT_ALLOWED;
        if (one.role(candidate) == null || one.role(candidate) == CompanyRole.OWNER) return CompanyResult.NOT_ALLOWED;
        boolean handOver = role == CompanyRole.OWNER && listed(one);
        if (!handOver && !ownerAway(one, now)) return CompanyResult.OWNER_NOT_AWAY;
        if (one.vote != null) return CompanyResult.VOTE_RUNNING;
        if (owned(candidate) >= rules.mostOwned()) return CompanyResult.OWNS_ENOUGH;
        one.vote = Company.Vote.owner(candidate, !handOver, voteEnd(now));
        changed(one);
        return CompanyResult.OK;
    }

    /** The owner of a listed company asks its shareholders for {@code shares} new shares at {@code price}. */
    public synchronized CompanyResult callIssueVote(UUID company, UUID by, int shares, long price, CompanyRules rules,
            long now) {
        Company one = get(company);
        CompanyResult may = mayAsk(one, by, rules);
        if (may == CompanyResult.OK) may = market().mayIssue(one, shares, price, now);
        if (may != CompanyResult.OK) return may;
        one.vote = Company.Vote.issue(shares, price, voteEnd(now));
        changed(one);
        return CompanyResult.OK;
    }

    /** The owner of a listed company asks its shareholders to close it. */
    public synchronized CompanyResult callCloseVote(UUID company, UUID by, CompanyRules rules, long now) {
        Company one = get(company);
        CompanyResult may = mayAsk(one, by, rules);
        if (may != CompanyResult.OK) return may;
        one.vote = Company.Vote.close(voteEnd(now));
        changed(one);
        return CompanyResult.OK;
    }

    private CompanyResult mayAsk(Company one, UUID by, CompanyRules rules) {
        if (!rules.enabled()) return CompanyResult.DISABLED;
        if (one == null) return CompanyResult.NO_COMPANY;
        if (!one.may(by, CompanyPermission.OWN)) return CompanyResult.NOT_ALLOWED;
        if (!listed(one)) return CompanyResult.NOT_LISTED;
        if (votesPaused(one)) return CompanyResult.TRADING_OFF;
        return one.vote != null ? CompanyResult.VOTE_RUNNING : CompanyResult.OK;
    }

    private static long voteEnd(long now) { return now + CompanyRules.VOTE_DAYS * CompanyRules.DAY; }

    /** @param seen the {@link VoteView#id()} of the vote that was shown; an answer never counts for another one */
    public synchronized CompanyResult castVote(UUID company, UUID by, long seen, boolean yes) {
        Company one = get(company);
        if (one == null) return CompanyResult.NO_COMPANY;
        if (one.vote == null) return CompanyResult.NO_VOTE;
        if (one.vote.id() != seen) return CompanyResult.VOTE_CHANGED;
        if (votesPaused(one)) return CompanyResult.TRADING_OFF;
        if (one.shares(by) <= 0) return CompanyResult.NO_SHARES;
        one.vote.votes.put(by, yes);
        changed(one);
        return CompanyResult.OK;
    }

    /** The open vote of a company as {@code viewer} sees it; null without one. The caller checks who may look. */
    public synchronized VoteView vote(Company one, UUID viewer) {
        Company.Vote vote = one.vote;
        if (vote == null) return null;
        long[] sum = weigh(one, vote);
        return new VoteView(vote.id(), vote.kind, vote.candidate, vote.shares, vote.price, vote.endsAt, sum[0], sum[1],
                vote.votes.get(viewer));
    }

    /** The votes for and against, each worth the shares its voter holds right now. */
    private static long[] weigh(Company one, Company.Vote vote) {
        long yes = 0L;
        long no = 0L;
        for (Map.Entry<UUID, Boolean> cast : vote.votes.entrySet()) {
            if (cast.getValue()) yes += one.shares(cast.getKey());
            else no += one.shares(cast.getKey());
        }
        return new long[] {yes, no};
    }

    /** Counts a vote that has run out and does what it decided. @return whether that closed the company */
    private boolean endVote(Company one, CompanyRules rules, long now, WindUp windUp) {
        Company.Vote vote = one.vote;
        one.vote = null;
        changed(one);
        long[] sum = weigh(one, vote);
        if (sum[0] <= sum[1]) return false;
        switch (vote.kind) {
            case OWNER -> {
                CompanyRole role = vote.candidate == null ? null : one.role(vote.candidate);
                if (role != null && role != CompanyRole.OWNER && owned(vote.candidate) < rules.mostOwned())
                    handOver(one, vote.candidate, now);
            }
            case ISSUE -> { if (market() != null) market().issue(one, vote.shares, vote.price, now); }
            case CLOSE -> {
                finish(one, windUp);
                return true;
            }
        }
        return false;
    }

    // --- the share market --------------------------------------------------------------------

    private ShareMarket market() { return owner() == null ? null : owner().shareMarket(); }

    private boolean listed(Company one) { return market() != null && market().isListed(one.id); }

    /** A listed company's votes stand still together with its share trading. */
    private boolean votesPaused(Company one) { return listed(one) && market().paused(); }

    /** The company is on the market now: nobody can found along any more, and only a vote makes a new owner. */
    public synchronized void onListed(Company one) {
        one.founding = false;
        one.vote = null;
        one.invites.removeIf(open -> open.role() == CompanyRole.OWNER || open.founder());
        reached(one.owner(), Milestone.COMPANY_LISTED);
        changed(one);
    }

    /**
     * Moves shares that have been paid for; for the share market only. Without {@code from} they are new, without
     * {@code to} they cease to exist.
     */
    public synchronized void moveShares(Company one, UUID from, UUID to, int count) {
        if (count <= 0 || from != null && one.shares(from) < count)
            throw new IllegalArgumentException("not that many shares to move");
        if (from != null && one.shares(from) == count) one.shares.remove(from);
        else if (from != null) one.shares.merge(from, -count, Integer::sum);
        if (to != null) one.shares.merge(to, count, Math::addExact);
        reached(to, Milestone.COMPANY_SHARES);
        changed(one);
    }

    // --- closing -----------------------------------------------------------------------------

    public synchronized CompanyResult close(UUID company, UUID by, boolean operator, WindUp windUp) {
        Company one = get(company);
        if (one == null) return CompanyResult.NO_COMPANY;
        if (!operator && !one.may(by, CompanyPermission.OWN)) return CompanyResult.NOT_ALLOWED;
        if (EconomyHealth.frozen()) return CompanyResult.FAILED;
        // With every share gone (all shareholders were erased) there is nobody left to ask.
        if (!operator && listed(one) && one.totalShares() > 0) return CompanyResult.NEEDS_VOTE;
        finish(one, windUp);
        return CompanyResult.OK;
    }

    /**
     * Ends a company: everything it has standing is wound up, wages owed are paid, the rest is divided by
     * shares to the credit and the few credits that do not divide go to the largest holder. With nobody left to pay, it goes to the Reserve.
     */
    private void finish(Company one, WindUp windUp) {
        // Open orders for its shares first: what the company itself had set aside for a buy-back is divided too.
        if (market() != null) market().closed(one.id);
        UUID heir = heir(one);
        windUp.run(one, heir);
        payOwed(one);
        int total = one.totalShares();
        long left = balance(one);
        for (Map.Entry<UUID, Integer> held : List.copyOf(one.shares.entrySet())) {
            long part = part(left, held.getValue(), total);
            if (part > 0L) owner().execute(LedgerPlan.of(one.account(), account(held.getKey()), part,
                    TransactionType.COMPANY_PROFIT_SHARE));
        }
        left = balance(one);
        if (left > 0L && (heir == null || !owner().execute(LedgerPlan.of(one.account(), account(heir), left,
                TransactionType.COMPANY_PROFIT_SHARE)).ok()))
            owner().execute(LedgerPlan.of(one.account(), SystemAccountId.RESERVE, left, TransactionType.COMPANY_PROFIT_SHARE));
        companies.remove(one.id);
        if (ledger() != null) ledger().dropCompany(one.account());
        changed(one);
    }

    /** What {@code held} of {@code total} shares get of {@code credits}, rounded down to a whole credit. */
    static long part(long credits, long held, long total) {
        return java.math.BigInteger.valueOf(credits).multiply(java.math.BigInteger.valueOf(held))
                .divide(java.math.BigInteger.valueOf(total)).longValueExact();
    }

    /** Who gets what cannot be divided: the largest holder, the owner among equals; the owner when nobody holds a share. */
    private static UUID heir(Company one) {
        UUID best = one.owner();
        for (Map.Entry<UUID, Integer> held : one.shares.entrySet())
            if (best == null || held.getValue() > one.shares(best)) best = held.getKey();
        return best;
    }

    // --- player data -------------------------------------------------------------------------

    /**
     * Erases a player: their place, invitations, votes and wages owed go, and their shares go back to the
     * company and are removed. Without its owner a company goes to the largest remaining holder; without one it
     * closes. Must run before the ledger forgets the player.
     */
    public synchronized void forgetPlayer(UUID player, WindUp windUp, long now) {
        // Also for companies they have nothing else to do with: an open order alone is not in a company's own row.
        if (market() != null) market().forgetPlayer(player);
        for (Company one : List.copyOf(companies.values())) {
            if (!one.mentions(player)) continue;
            boolean owned = one.role(player) == CompanyRole.OWNER;
            one.staff.remove(player);
            one.left.remove(player);
            one.paidIn.remove(player);
            one.owed.remove(player);
            if (one.shares.remove(player) != null) one.founding = false;
            one.invites.removeIf(open -> open.player().equals(player));
            if (one.vote != null) {
                if (one.vote.names(player)) one.vote = null;
                else one.vote.votes.remove(player);
            }
            if (owned) {
                UUID next = heir(one);
                // While the economy stands still nothing can be paid out: it stays, naming nobody, until housekeeping ends it.
                if (next != null) handOver(one, next, now);
                else if (!EconomyHealth.frozen()) finish(one, windUp);
            }
            changed(one);
        }
    }

    /** Everything this store keeps about one player. Other people are not in it, not even as a count. */
    public synchronized JsonArray exportFor(UUID player) {
        JsonArray out = new JsonArray();
        for (Company one : companies.values()) {
            if (!one.mentions(player)) continue;
            JsonObject row = new JsonObject();
            row.addProperty("company", one.name);
            Company.Staff staff = one.staff.get(player);
            if (staff != null) {
                row.addProperty("role", staff.role.name());
                row.addProperty("daily_wage", staff.wage);
                if (staff.role == CompanyRole.OWNER) row.addProperty("last_seen_as_owner", one.ownerSeen);
            } else staff = one.left.get(player);
            if (staff != null) {
                row.addProperty("counted_day", staff.day);
                row.addProperty("seconds_online_that_day", staff.seconds);
                row.addProperty("items_taken_that_day", staff.items);
                row.addProperty("credits_spent_that_day", staff.spent);
            }
            row.addProperty("paid_in", one.paidIn.getOrDefault(player, 0L));
            row.addProperty("shares", one.shares(player));
            row.addProperty("wages_owed", one.owed(player));
            for (Company.Invite open : one.invites) if (open.player().equals(player)) {
                row.addProperty("invited_as", open.role().name());
                row.addProperty("invited_at", open.at());
            }
            if (one.vote != null) {
                if (one.vote.names(player)) row.addProperty("candidate", true);
                if (one.vote.votes.containsKey(player)) row.addProperty("vote", one.vote.votes.get(player));
            }
            out.add(row);
        }
        return out;
    }

    // --- helpers -----------------------------------------------------------------------------

    static long day(long now) { return Math.floorDiv(now, CompanyRules.DAY); }

    private static AccountId account(UUID player) { return new PlayerAccountId(player); }

    private long spendable(UUID player) { return ledger() == null ? 0L : ledger().spendable(player); }

    private static long saturated(long a, long b) {
        long sum = a + b;
        return sum < 0L ? Long.MAX_VALUE : sum;
    }

    private void changed(Company one) {
        one.revision++;
        revision++;
        setDirty();
    }

    private synchronized List<Company> rows() { return List.copyOf(companies.values()); }

    private static CompanySection fromRows(List<Company> rows) {
        CompanySection section = new CompanySection();
        for (Company one : rows) if (CompanyAccountId.isCompany(one.id())) section.companies.put(one.id(), one);
        return section;
    }
}
