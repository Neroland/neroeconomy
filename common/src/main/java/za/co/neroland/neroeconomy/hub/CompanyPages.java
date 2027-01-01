package za.co.neroland.neroeconomy.hub;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import za.co.neroland.neroeconomy.company.CompanyRules;

/**
 * The Company tab's pages: the viewer's companies and invitations, one company's overview, its staff,
 * its invitations, its books and its settings, and the founding form.
 *
 * <p>This is the one tab whose pages carry names: a company's, and the names of its staff, which the
 * server looks up when it builds the page and sends to that company's staff alone. Rows of people
 * are identified by a made-up id; the player's own id stays on the server. Pure Java.
 */
public final class CompanyPages {
    public static final int HOME_ROWS = 6;
    public static final int STAFF_ROWS = 6;
    public static final int INVITE_ROWS = 6;
    public static final int BOOK_ROWS = 6;
    public static final int ORDER_ROWS = 3;

    // --- header names ------------------------------------------------------------------------
    public static final String VIEW = "view";
    public static final String ENABLED = "enabled";
    public static final String AT_REGISTRY = "at_registry";
    public static final String COMPANIES = "companies";
    public static final String INVITES = "invites";
    public static final String FEE = "fee";
    public static final String MIN_CAPITAL = "min_capital";
    public static final String SPENDABLE = "spendable";
    /** The viewer's role in the company on screen: 1 worker, 2 manager, 3 owner; 0 for a shareholder who left. */
    public static final String ROLE = "role";
    public static final String LOGO = "logo";
    public static final String BALANCE = "c_balance";
    public static final String FREE = "free";
    public static final String OWED = "owed";
    public static final String STAFF = "staff";
    public static final String MAX_STAFF = "max_staff";
    public static final String MY_WAGE = "my_wage";
    public static final String MY_OWED = "my_owed";
    public static final String MY_SHARES = "my_shares";
    /** What the viewer may still take out of the vault today; -1 for no limit. */
    public static final String ITEMS_LEFT = "items_left";
    /** What the viewer may still spend today; -1 for no limit. */
    public static final String CREDITS_LEFT = "credits_left";
    public static final String WORKER_ITEMS = "worker_items";
    public static final String MANAGER_CREDITS = "manager_credits";
    public static final String WAGE_CAP = "wage_cap";
    public static final String ACTING = "acting";
    /** Whether a founder can still be invited. */
    public static final String FOUNDING = "founding";
    /** Milliseconds a running vote has left; 0 for no vote. */
    public static final String VOTE_LEFT = SharePages.VOTE_LEFT;
    public static final String OWNER_AWAY = "owner_away";
    public static final String INCOME = "income";
    public static final String WAGES = "wages";
    public static final String COSTS = "costs";
    public static final String SHARED = "shared";
    /** Header text: the company's name, and the name of whoever a running vote is about. */
    public static final String NAME = "name";
    public static final String CANDIDATE = "candidate";

    // --- row titles ----------------------------------------------------------------------------
    public static final String ROW_COMPANY = "gui.neroeconomy.hub.company.row.company";
    public static final String ROW_INVITE = "gui.neroeconomy.hub.company.row.invite";
    public static final String ROW_STAFF = "gui.neroeconomy.hub.company.row.staff";
    public static final String ROW_INVITED = "gui.neroeconomy.hub.company.row.invited";
    public static final String ROW_ONLINE = "gui.neroeconomy.hub.company.row.online";
    public static final String ROW_DAY = "gui.neroeconomy.hub.company.row.day";

    /** Every row key a page can carry, for the lang check. */
    public static final List<String> KEYS = List.of(ROW_COMPANY, ROW_INVITE, ROW_STAFF, ROW_INVITED, ROW_ONLINE, ROW_DAY);

    /** Row flags. */
    public static final int FLAG_ACTING = HubPage.FLAG_A;
    public static final int FLAG_SELF = HubPage.FLAG_A;
    public static final int FLAG_ONLINE = HubPage.FLAG_B;
    public static final int FLAG_FOUNDER = HubPage.FLAG_C;

    private CompanyPages() { }

    /** One of the viewer's companies. {@code role} as {@link #ROLE}. */
    public record CompanyLine(UUID company, String name, int logo, int role, int staff, boolean acting) { }

    /** An invitation the viewer has. */
    public record InviteLine(UUID company, String name, int logo, int role, boolean founder, long leftMillis) { }

    /** Somebody on the staff, somebody invited, or somebody online who could be. */
    public record Person(UUID player, String name, int role, long wage, int shares, long owed, boolean online,
            boolean self, boolean founder, long leftMillis) {
        static Person online(UUID player, String name) {
            return new Person(player, name, 0, 0L, 0, 0L, true, false, false, 0L);
        }
    }

    /** One day of the books. */
    public record Day(long daysAgo, long income, long wages, long costs, long shared) {
        public long profit() { return income - wages - costs; }
    }

    /**
     * One page's worth of facts.
     *
     * @param company the company on screen; null on HOME and the founding form
     * @param facts   the header numbers
     * @param people  the staff on the staff page, or those invited on the invite page
     * @param online  players who could be invited
     * @param days    the books, newest first
     * @param orders  the company's own open orders for its shares
     */
    public record CompanyView(HubAction.CompanyView view, UUID company, String name, String candidate,
            Map<String, Long> facts, List<CompanyLine> companies, List<InviteLine> invites, List<Person> people,
            List<Person> online, List<Day> days, List<SharePages.OrderLine> orders) {
        public CompanyView(HubAction.CompanyView view, UUID company, String name, String candidate,
                Map<String, Long> facts, List<CompanyLine> companies, List<InviteLine> invites, List<Person> people,
                List<Person> online, List<Day> days) {
            this(view, company, name, candidate, facts, companies, invites, people, online, days, List.of());
        }
    }

    /** The id a person's row has on one company's pages: it says nothing about the player it stands for. */
    static UUID personId(UUID company, UUID player) {
        return UUID.nameUUIDFromBytes(("company|" + company + '|' + player).getBytes(StandardCharsets.UTF_8));
    }

    /**
     * The id of an invitation's row. Not the company's own: whoever is offered a company they already work for has both
     * rows on the page, and a click on one must never mean the other.
     */
    static UUID inviteId(UUID company) {
        return UUID.nameUUIDFromBytes(("company-invite|" + company).getBytes(StandardCharsets.UTF_8));
    }

    public static HubPages.Built build(CompanyView view, long requestedPage) {
        List<HubPage.Row> rows = new ArrayList<>();
        List<HubPages.RowRef> refs = new ArrayList<>();
        int perPage = HOME_ROWS;
        long[] series = null;
        switch (view.view()) {
            case HOME -> {
                for (InviteLine line : view.invites())
                    add(rows, refs, HubPages.RowRef.Kind.COMPANY_INVITE, inviteId(line.company()),
                            line.company().toString(), ROW_INVITE, line.name(), new long[] { line.logo(), line.role(), line.leftMillis() },
                            line.founder() ? FLAG_FOUNDER : 0);
                for (CompanyLine line : view.companies())
                    add(rows, refs, HubPages.RowRef.Kind.COMPANY, line.company(), line.company().toString(), ROW_COMPANY,
                            line.name(), new long[] { line.logo(), line.role(), line.staff() },
                            line.acting() ? FLAG_ACTING : 0);
            }
            case STAFF -> {
                perPage = STAFF_ROWS;
                for (Person one : view.people())
                    add(rows, refs, HubPages.RowRef.Kind.COMPANY_STAFF, personId(view.company(), one.player()),
                            one.player().toString(), ROW_STAFF, one.name(),
                            new long[] { one.role(), one.wage(), one.shares(), one.owed() },
                            (one.self() ? FLAG_SELF : 0) | (one.online() ? FLAG_ONLINE : 0));
            }
            case INVITE -> {
                perPage = INVITE_ROWS;
                for (Person one : view.people())
                    add(rows, refs, HubPages.RowRef.Kind.COMPANY_INVITED, personId(view.company(), one.player()),
                            one.player().toString(), ROW_INVITED, one.name(),
                            new long[] { one.role(), one.leftMillis() }, one.founder() ? FLAG_FOUNDER : 0);
                for (Person one : view.online())
                    add(rows, refs, HubPages.RowRef.Kind.COMPANY_ONLINE, personId(view.company(), one.player()),
                            one.player().toString(), ROW_ONLINE, one.name(), new long[0], FLAG_ONLINE);
            }
            case BOOKS -> {
                perPage = BOOK_ROWS;
                int index = 0;
                for (Day day : view.days())
                    add(rows, refs, HubPages.RowRef.Kind.DATA, HubPages.lineId("book", "", 0, index++), "", ROW_DAY, "",
                            new long[] { day.daysAgo(), day.income(), day.wages(), day.costs(), day.profit(), day.shared() },
                            0);
                series = bars(view.days());
            }
            case SHARES -> {
                perPage = ORDER_ROWS;
                SharePages.addOrders(rows, refs, view.company(), view.orders());
            }
            default -> { }
        }
        int pages = HubPage.pages(rows.size(), perPage);
        int page = HubPage.clampPage(requestedPage, pages);
        int from = Math.min(rows.size(), page * perPage);
        int to = Math.min(rows.size(), from + perPage);
        Map<UUID, HubPages.RowRef> shown = new LinkedHashMap<>();
        for (int index = from; index < to; index++) shown.put(rows.get(index).id(), refs.get(index));
        Map<String, Long> numbers = new LinkedHashMap<>();
        numbers.put(VIEW, (long) view.view().ordinal());
        numbers.putAll(view.facts());
        Map<String, String> keys = new LinkedHashMap<>();
        if (view.company() != null) keys.put(NAME, view.name());
        if (view.candidate() != null && !view.candidate().isEmpty()) keys.put(CANDIDATE, view.candidate());
        return new HubPages.Built(new HubPage(0, 0, HubTab.COMPANY, page, pages, rows.subList(from, to), numbers, keys,
                series), shown);
    }

    private static void add(List<HubPage.Row> rows, List<HubPages.RowRef> refs, HubPages.RowRef.Kind kind, UUID id,
            String what, String title, String name, long[] nums, int flags) {
        rows.add(new HubPage.Row(id, "", title, List.of(name == null ? "" : name), nums, flags));
        refs.add(new HubPages.RowRef(kind, id, what, 0));
    }

    /** What came in and what went out on each of the last 30 days, oldest first: in, out, in, out ... */
    static long[] bars(List<Day> days) {
        long[] out = new long[CompanyRules.BOOK_DAYS * 2];
        for (Day day : days) {
            if (day.daysAgo() < 0L || day.daysAgo() >= CompanyRules.BOOK_DAYS) continue;
            int at = (int) (CompanyRules.BOOK_DAYS - 1 - day.daysAgo()) * 2;
            out[at] = Math.max(0L, day.income());
            out[at + 1] = Math.max(0L, day.wages() + day.costs());
        }
        return out;
    }
}
