package za.co.neroland.neroeconomy.company;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import za.co.neroland.neroeconomy.api.CompanyAccountId;

/**
 * One company: name and logo, staff, shares, what it still owes in wages, open invitations and its books.
 * Its credits are in the ledger under {@link #account()} and its goods in the vault under the same account.
 *
 * <p>The only things about a player in here are ids, for the staff, the shares, wages owed and invitations.
 * A name is never stored. Everything is changed by {@link CompanySection} only.
 */
public final class Company {
    static final Codec<UUID> ID = Codec.STRING.xmap(UUID::fromString, UUID::toString);

    /** One member of the staff. {@code seconds} online, {@code items} taken and {@code spent} count for {@code day} only. */
    static final class Staff {
        CompanyRole role;
        long wage;
        long day;
        int seconds;
        int items;
        long spent;

        Staff(CompanyRole role, long wage) { this.role = role; this.wage = wage; }

        /** Starts the day's counters again when the day has changed. */
        void on(long today) {
            if (day == today) return;
            day = today;
            seconds = 0;
            items = 0;
            spent = 0L;
        }
    }

    /** An open invitation: to join as {@code role}, as a co-founder ({@code founder}), or to take the company over. */
    public record Invite(UUID player, CompanyRole role, boolean founder, long at) {
        static final Codec<Invite> CODEC = RecordCodecBuilder.create(i -> i.group(
                ID.fieldOf("player").forGetter(Invite::player),
                Codec.STRING.xmap(CompanyRole::parse, CompanyRole::name).fieldOf("role").forGetter(Invite::role),
                Codec.BOOL.optionalFieldOf("founder", false).forGetter(Invite::founder),
                Codec.LONG.fieldOf("at").forGetter(Invite::at)).apply(i, Invite::new));
    }

    /** What a vote is about. Saved by name: append only. Only a listed company votes on anything but its owner. */
    public enum VoteKind {
        /** A new owner. */
        OWNER,
        /** More new shares, offered by the company. */
        ISSUE,
        /** Closing the company. */
        CLOSE;

        static VoteKind parse(String name) {
            for (VoteKind one : values()) if (one.name().equals(name)) return one;
            return OWNER;
        }
    }

    /**
     * An open vote: one vote a share, most of the votes cast wins. {@code candidate} is there for a new owner only,
     * {@code shares} and {@code price} for new shares only. One that is {@code away} was called because the owner
     * is gone, and ends when they come back.
     */
    static final class Vote {
        final VoteKind kind;
        final UUID candidate;
        final int shares;
        final long price;
        final boolean away;
        final long endsAt;
        final Map<UUID, Boolean> votes = new LinkedHashMap<>();

        private Vote(VoteKind kind, UUID candidate, int shares, long price, boolean away, long endsAt) {
            this.kind = kind;
            this.candidate = candidate;
            this.shares = shares;
            this.price = price;
            this.away = away;
            this.endsAt = endsAt;
        }

        static Vote owner(UUID candidate, boolean away, long endsAt) {
            return new Vote(VoteKind.OWNER, candidate, 0, 0L, away, endsAt);
        }

        static Vote issue(int shares, long price, long endsAt) {
            return new Vote(VoteKind.ISSUE, null, shares, price, false, endsAt);
        }

        static Vote close(long endsAt) { return new Vote(VoteKind.CLOSE, null, 0, 0L, false, endsAt); }

        boolean names(UUID player) { return player.equals(candidate); }

        /** Which vote this is: no two of a company share both the moment they end and the kind. */
        long id() { return endsAt * 8L + kind.ordinal(); }

        // A vote saved before there were kinds is one for a new owner, called while the old one was away.
        static final Codec<Vote> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.xmap(VoteKind::parse, VoteKind::name).optionalFieldOf("kind", VoteKind.OWNER)
                        .forGetter(v -> v.kind),
                ID.optionalFieldOf("candidate").forGetter(v -> Optional.ofNullable(v.candidate)),
                Codec.INT.optionalFieldOf("shares", 0).forGetter(v -> v.shares),
                Codec.LONG.optionalFieldOf("price", 0L).forGetter(v -> v.price),
                Codec.BOOL.optionalFieldOf("away", true).forGetter(v -> v.away),
                Codec.LONG.fieldOf("ends").forGetter(v -> v.endsAt),
                Codec.unboundedMap(ID, Codec.BOOL).optionalFieldOf("votes", Map.of()).forGetter(v -> v.votes))
                .apply(i, (kind, candidate, shares, price, away, ends, votes) -> {
                    Vote vote = new Vote(kind, candidate.orElse(null), shares, price, away, ends);
                    vote.votes.putAll(votes);
                    return vote;
                }));
    }

    final UUID id;
    /** Counts this company's changes, so that an open page knows when to be built again. Not saved. */
    long revision;
    final long foundedAt;
    String name;
    CompanyLogo logo;
    /** When the owner was last online. */
    long ownerSeen;
    /** Whether co-founders can still pay in. */
    boolean founding = true;
    int workerItems = 64;
    long managerCredits = 1_000L;
    final Map<UUID, Staff> staff = new LinkedHashMap<>();
    /** The counters of people who left today: whoever comes back the same day goes on where they stopped. */
    final Map<UUID, Staff> left = new LinkedHashMap<>();
    final Map<UUID, Long> paidIn = new LinkedHashMap<>();
    final Map<UUID, Integer> shares = new LinkedHashMap<>();
    final Map<UUID, Long> owed = new LinkedHashMap<>();
    final List<Invite> invites = new ArrayList<>();
    final List<BookDay> books = new ArrayList<>();
    /** Every day that has left {@link #books}, added up. */
    BookDay older = new BookDay(0L, 0L, 0L, 0L, 0L);
    Vote vote;

    Company(UUID id, String name, CompanyLogo logo, long foundedAt) {
        this.id = id;
        this.name = name;
        this.logo = logo;
        this.foundedAt = foundedAt;
        this.ownerSeen = foundedAt;
    }

    // --- what everybody may know -------------------------------------------------------------

    public UUID id() { return id; }
    public String name() { return name; }
    public CompanyLogo logo() { return logo; }
    public long foundedAt() { return foundedAt; }
    public CompanyAccountId account() { return new CompanyAccountId(id); }
    public int staffCount() { return staff.size(); }

    // --- for the staff -----------------------------------------------------------------------

    public CompanyRole role(UUID player) { Staff one = staff.get(player); return one == null ? null : one.role; }
    public boolean may(UUID player, CompanyPermission what) { return what.allows(role(player)); }
    public UUID owner() {
        for (Map.Entry<UUID, Staff> one : staff.entrySet()) if (one.getValue().role == CompanyRole.OWNER) return one.getKey();
        return null;
    }
    public List<UUID> staff() { return List.copyOf(staff.keySet()); }
    public long wage(UUID player) { Staff one = staff.get(player); return one == null ? 0L : one.wage; }
    public int shares(UUID player) { return shares.getOrDefault(player, 0); }
    public Map<UUID, Integer> shares() { return Map.copyOf(shares); }
    public int totalShares() { int sum = 0; for (int part : shares.values()) sum += part; return sum; }
    public long owed(UUID player) { return owed.getOrDefault(player, 0L); }
    public long owedTotal() { long sum = 0L; for (long part : owed.values()) sum += part; return sum; }
    public List<Invite> invites() { return List.copyOf(invites); }
    public int workerItems() { return workerItems; }
    public long managerCredits() { return managerCredits; }
    public boolean founding() { return founding; }
    /** Who is put forward as the new owner; null without a vote or when it is about something else. */
    public UUID candidate() { return vote == null ? null : vote.candidate; }
    public long voteEnds() { return vote == null ? 0L : vote.endsAt; }

    /** The last days with anything in them, newest first. */
    public List<BookDay> books() {
        List<BookDay> out = new ArrayList<>(books);
        java.util.Collections.reverse(out);
        return out;
    }

    /** Everything since the founding. */
    public BookDay total() {
        BookDay sum = older;
        for (BookDay one : books) sum = sum.plus(one.income(), one.wages(), one.costs(), one.shared());
        return sum;
    }

    void book(long day, long income, long wages, long costs, long shared) {
        int last = books.size() - 1;
        if (last >= 0 && books.get(last).day() >= day) books.set(last, books.get(last).plus(income, wages, costs, shared));
        else books.add(new BookDay(day, income, wages, costs, shared));
        trim(day);
    }

    void trim(long day) {
        while (!books.isEmpty() && books.get(0).day() <= day - CompanyRules.BOOK_DAYS) {
            BookDay gone = books.remove(0);
            older = older.plus(gone.income(), gone.wages(), gone.costs(), gone.shared());
        }
    }

    boolean mentions(UUID player) {
        return staff.containsKey(player) || left.containsKey(player) || shares.containsKey(player) || paidIn.containsKey(player)
                || owed.containsKey(player) || invites.stream().anyMatch(one -> one.player().equals(player))
                || vote != null && (vote.names(player) || vote.votes.containsKey(player));
    }

    // --- persistence -------------------------------------------------------------------------

    /** One player's row: everything a company keeps about a player who is on the staff, left today, holds shares or is owed pay. */
    private record Row(UUID player, Optional<String> role, long wage, long day, int seconds, int items, long spent,
            long paid, int shares, long owed) {
        static final Codec<Row> CODEC = RecordCodecBuilder.create(i -> i.group(
                ID.fieldOf("player").forGetter(Row::player),
                Codec.STRING.optionalFieldOf("role").forGetter(Row::role),
                Codec.LONG.optionalFieldOf("wage", 0L).forGetter(Row::wage),
                Codec.LONG.optionalFieldOf("day", 0L).forGetter(Row::day),
                Codec.INT.optionalFieldOf("seconds", 0).forGetter(Row::seconds),
                Codec.INT.optionalFieldOf("items", 0).forGetter(Row::items),
                Codec.LONG.optionalFieldOf("spent", 0L).forGetter(Row::spent),
                Codec.LONG.optionalFieldOf("paid_in", 0L).forGetter(Row::paid),
                Codec.INT.optionalFieldOf("shares", 0).forGetter(Row::shares),
                Codec.LONG.optionalFieldOf("owed", 0L).forGetter(Row::owed)).apply(i, Row::new));
    }

    private List<Row> rows() {
        java.util.Set<UUID> players = new java.util.LinkedHashSet<>(staff.keySet());
        players.addAll(left.keySet());
        players.addAll(paidIn.keySet());
        players.addAll(shares.keySet());
        players.addAll(owed.keySet());
        List<Row> out = new ArrayList<>();
        for (UUID player : players) {
            boolean here = staff.containsKey(player);
            Staff one = here ? staff.get(player) : left.get(player);
            out.add(new Row(player, here ? Optional.of(one.role.name()) : Optional.empty(), here ? one.wage : 0L,
                    one == null ? 0L : one.day, one == null ? 0 : one.seconds, one == null ? 0 : one.items,
                    one == null ? 0L : one.spent, paidIn.getOrDefault(player, 0L), shares(player), owed(player)));
        }
        return out;
    }

    static final Codec<Company> CODEC = RecordCodecBuilder.create(i -> i.group(
            ID.fieldOf("id").forGetter(Company::id),
            Codec.STRING.fieldOf("name").forGetter(Company::name),
            Codec.INT.optionalFieldOf("logo", CompanyLogo.DEFAULT.packed()).forGetter(c -> c.logo.packed()),
            Codec.LONG.fieldOf("founded").forGetter(Company::foundedAt),
            Codec.LONG.fieldOf("owner_seen").forGetter(c -> c.ownerSeen),
            Codec.BOOL.optionalFieldOf("founding", false).forGetter(Company::founding),
            Codec.INT.optionalFieldOf("worker_items", 64).forGetter(Company::workerItems),
            Codec.LONG.optionalFieldOf("manager_credits", 1_000L).forGetter(Company::managerCredits),
            Row.CODEC.listOf().optionalFieldOf("people", List.of()).forGetter(Company::rows),
            Invite.CODEC.listOf().optionalFieldOf("invites", List.of()).forGetter(Company::invites),
            BookDay.CODEC.listOf().optionalFieldOf("books", List.of()).forGetter(c -> List.copyOf(c.books)),
            BookDay.CODEC.optionalFieldOf("older").forGetter(c -> Optional.of(c.older)),
            Vote.CODEC.optionalFieldOf("vote").forGetter(c -> Optional.ofNullable(c.vote)))
            .apply(i, Company::load));

    private static Company load(UUID id, String name, int logo, long founded, long ownerSeen, boolean founding, int items,
            long credits, List<Row> rows, List<Invite> invites, List<BookDay> books, Optional<BookDay> older,
            Optional<Vote> vote) {
        Company company = new Company(id, name, CompanyLogo.unpack(logo), founded);
        company.ownerSeen = ownerSeen;
        company.founding = founding;
        company.workerItems = Math.max(0, items);
        company.managerCredits = Math.max(0L, credits);
        for (Row row : rows) {
            if (row.role().isPresent() || row.day() > 0L) {
                Staff one = new Staff(CompanyRole.parse(row.role().orElse("")), Math.max(0L, row.wage()));
                one.day = row.day();
                one.seconds = row.seconds();
                one.items = row.items();
                one.spent = row.spent();
                (row.role().isPresent() ? company.staff : company.left).put(row.player(), one);
            }
            if (row.paid() > 0L) company.paidIn.put(row.player(), row.paid());
            if (row.shares() > 0) company.shares.put(row.player(), row.shares());
            if (row.owed() > 0L) company.owed.put(row.player(), row.owed());
        }
        company.invites.addAll(invites);
        company.books.addAll(books);
        older.ifPresent(sum -> company.older = sum);
        company.vote = vote.orElse(null);
        return company;
    }
}
