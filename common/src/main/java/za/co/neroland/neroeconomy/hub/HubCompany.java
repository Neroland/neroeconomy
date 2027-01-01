package za.co.neroland.neroeconomy.hub;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;

import za.co.neroland.neroeconomy.NeroEconomyCommon;
import za.co.neroland.neroeconomy.block.CompanyRegistryBlockEntity;
import za.co.neroland.neroeconomy.company.BookDay;
import za.co.neroland.neroeconomy.company.Company;
import za.co.neroland.neroeconomy.company.CompanyLogo;
import za.co.neroland.neroeconomy.company.CompanyPermission;
import za.co.neroland.neroeconomy.company.CompanyResult;
import za.co.neroland.neroeconomy.company.CompanyRole;
import za.co.neroland.neroeconomy.company.CompanyRules;
import za.co.neroland.neroeconomy.company.CompanySection;
import za.co.neroland.neroeconomy.company.CompanyWork;
import za.co.neroland.neroeconomy.company.shares.ShareMarket;
import za.co.neroland.neroeconomy.company.shares.ShareViews;
import za.co.neroland.neroeconomy.economy.EconomyStore;
import za.co.neroland.neroeconomy.economy.KnownAccounts;

/**
 * The Company tab of one open hub on the server: which company and which page of it is on screen, and
 * every company action, each through {@link CompanySection}, which checks the player's role again.
 * Names of staff are looked up when the page is built and sent only to that company's staff. Nothing
 * said here goes to a log.
 */
final class HubCompany {
    private final ServerPlayer player;
    private final BlockEntity anchor;
    private final HubActor actor;
    private HubAction.CompanyView view = HubAction.CompanyView.OVERVIEW;
    private UUID picked;

    HubCompany(ServerPlayer player, BlockEntity anchor, HubActor actor) {
        this.player = player;
        this.anchor = anchor;
        this.actor = actor;
    }

    private MinecraftServer server() { return player.level().getServer(); }

    private EconomyStore store() { return EconomyStore.get(server()); }

    private CompanySection companies() { return store().companies(); }

    private UUID self() { return player.getUUID(); }

    private static long now() { return NeroEconomyCommon.CURRENCY_PROVIDER.now(); }

    private void say(String key, Object... args) { player.sendSystemMessage(Component.translatable(key, args)); }

    private boolean atRegistry() { return anchor instanceof CompanyRegistryBlockEntity; }

    /** Companies the player works for, then those they only hold shares of. */
    private List<Company> mine() {
        Set<Company> out = new LinkedHashSet<>(companies().worksFor(self()));
        out.addAll(companies().sharesOnly(self()));
        return List.copyOf(out);
    }

    /** The company on screen: the picked one, else the one the hub acts for, else the first; null for none. */
    private Company current() {
        List<Company> mine = mine();
        if (!CompanyWork.enabled()) for (Company company : mine) if (ownOrders(company)) return company;
        for (Company company : mine) if (company.id().equals(picked)) return company;
        UUID acting = actor.id();
        for (Company company : mine) if (company.id().equals(acting)) return company;
        return mine.isEmpty() ? null : mine.get(0);
    }

    /** Whether the player owns this company and it has open orders for its own shares, which they may always cancel. */
    private boolean ownOrders(Company company) {
        if (company.role(self()) != CompanyRole.OWNER) return false;
        ShareViews.Own own = market().own(company.id(), company.id(), now());
        return own != null && !own.orders().isEmpty();
    }

    /** Whether the player only holds shares of a company on the stock market: they see what everybody sees. */
    private boolean investor(Company company, CompanyRole role) {
        return role == null && market().isListed(company.id());
    }

    private static int role(CompanyRole role) { return role == null ? 0 : role.ordinal() + 1; }

    /**
     * The page that can be shown: a page the player's role does not reach falls back to the overview. While
     * companies are switched off only the Shares page can be, for an owner who still has orders to cancel there.
     */
    static HubAction.CompanyView reachable(HubAction.CompanyView wanted, boolean enabled, boolean registry,
            boolean company, CompanyRole role, boolean listed, boolean ownOrders) {
        if (!enabled) return ownOrders ? HubAction.CompanyView.SHARES : HubAction.CompanyView.HOME;
        return switch (wanted) {
            case HOME -> wanted;
            case FOUND -> registry ? wanted : HubAction.CompanyView.HOME;
            case OVERVIEW -> company ? wanted : HubAction.CompanyView.HOME;
            // A listed company's books are for its staff; its shareholders see what everybody sees.
            case BOOKS -> !company ? HubAction.CompanyView.HOME
                    : listed && role == null ? HubAction.CompanyView.OVERVIEW : wanted;
            default -> {
                if (!company) yield HubAction.CompanyView.HOME;
                CompanyPermission needs = switch (wanted) {
                    case INVITE -> CompanyPermission.HIRE_WORKER;
                    case MANAGE -> CompanyPermission.OWN;
                    default -> CompanyPermission.VIEW;
                };
                yield needs.allows(role) ? wanted : HubAction.CompanyView.OVERVIEW;
            }
        };
    }

    // --- the page ----------------------------------------------------------------------------

    HubPages.Built build(int page) {
        boolean enabled = CompanyWork.enabled();
        Company company = current();
        CompanyRole role = company == null ? null : company.role(self());
        view = reachable(view, enabled, atRegistry(), company != null, role,
                company != null && market().isListed(company.id()), company != null && ownOrders(company));
        long now = now();
        CompanySection companies = companies();
        CompanyRules rules = CompanyWork.rules();
        List<Company> invitedBy = companies.invitesOf(self(), now);
        Map<String, Long> facts = new LinkedHashMap<>();
        facts.put(CompanyPages.ENABLED, enabled ? 1L : 0L);
        facts.put(CompanyPages.AT_REGISTRY, atRegistry() ? 1L : 0L);
        facts.put(CompanyPages.COMPANIES, (long) mine().size());
        facts.put(CompanyPages.INVITES, enabled ? invitedBy.size() : 0L);
        if (view != HubAction.CompanyView.SHARES) {
            facts.put(CompanyPages.FEE, rules.foundingFee());
            facts.put(CompanyPages.MIN_CAPITAL, rules.minCapital());
        }
        List<CompanyPages.CompanyLine> lines = new ArrayList<>();
        List<CompanyPages.InviteLine> invites = new ArrayList<>();
        // Also on the first page: the form is drawn as soon as it is opened, before its own page has arrived.
        if (view == HubAction.CompanyView.FOUND || view == HubAction.CompanyView.HOME)
            facts.put(CompanyPages.SPENDABLE, NeroEconomyCommon.CURRENCY_PROVIDER.spendable(self()));
        if (enabled && view == HubAction.CompanyView.HOME) {
            UUID acting = actor.id();
            for (Company one : mine())
                lines.add(new CompanyPages.CompanyLine(one.id(), one.name(), one.logo().packed(), role(one.role(self())),
                        investor(one, one.role(self())) ? 0 : one.staffCount(), one.id().equals(acting)));
            for (Company one : invitedBy) {
                Company.Invite invite = companies.inviteOf(one.id(), self(), now);
                if (invite != null) invites.add(new CompanyPages.InviteLine(one.id(), one.name(), one.logo().packed(),
                        role(invite.role()), invite.founder(), inviteLeft(invite, now)));
            }
        }
        // The bar of pages above the list is that of the company picked last.
        if (company != null) {
            facts.put(CompanyPages.ROLE, (long) role(role));
            facts.put(SharePages.LISTED, market().isListed(company.id()) ? 1L : 0L);
        }
        boolean shows = company != null && view != HubAction.CompanyView.HOME && view != HubAction.CompanyView.FOUND;
        if (!shows)
            return CompanyPages.build(new CompanyPages.CompanyView(view, null, "", "", facts, lines, invites, List.of(),
                    List.of(), List.of()), page);

        if (view == HubAction.CompanyView.SHARES) return shares(facts, company, role, now, page);
        facts(facts, company, role, now);
        if (view == HubAction.CompanyView.OVERVIEW)
            SharePages.putVote(facts, companies.vote(company, self()), now);
        String candidate = company.candidate() == null || role == null ? "" : name(company.candidate());
        List<CompanyPages.Person> people = new ArrayList<>();
        List<CompanyPages.Person> online = new ArrayList<>();
        List<CompanyPages.Day> days = new ArrayList<>();
        switch (view) {
            case STAFF -> people.addAll(staff(company));
            case INVITE -> {
                for (Company.Invite invite : company.invites()) {
                    if (companies.inviteOf(company.id(), invite.player(), now) == null) continue;
                    people.add(new CompanyPages.Person(invite.player(), name(invite.player()), role(invite.role()), 0L, 0,
                            0L, false, false, invite.founder(), inviteLeft(invite, now)));
                }
                for (ServerPlayer one : server().getPlayerList().getPlayers())
                    if (company.role(one.getUUID()) == null
                            && companies.inviteOf(company.id(), one.getUUID(), now) == null)
                        online.add(CompanyPages.Person.online(one.getUUID(), one.getScoreboardName()));
                online.sort(Comparator.comparing(CompanyPages.Person::name, String.CASE_INSENSITIVE_ORDER));
            }
            case BOOKS -> {
                long today = Math.floorDiv(now, CompanyRules.DAY);
                for (BookDay day : company.books())
                    days.add(new CompanyPages.Day(today - day.day(), day.income(), day.wages(), day.costs(), day.shared()));
                BookDay total = company.total();
                facts.put(CompanyPages.INCOME, total.income());
                facts.put(CompanyPages.WAGES, total.wages());
                facts.put(CompanyPages.COSTS, total.costs());
                facts.put(CompanyPages.SHARED, total.shared());
            }
            default -> { }
        }
        return CompanyPages.build(new CompanyPages.CompanyView(view, company.id(), company.name(), candidate, facts,
                lines, invites, people, online, days), page);
    }

    private void facts(Map<String, Long> facts, Company company, CompanyRole role, long now) {
        CompanySection companies = companies();
        CompanyRules rules = CompanyWork.rules();
        facts.put(CompanyPages.ROLE, (long) role(role));
        facts.put(CompanyPages.LOGO, (long) company.logo().packed());
        facts.put(CompanyPages.MY_WAGE, company.wage(self()));
        facts.put(CompanyPages.MY_OWED, company.owed(self()));
        facts.put(CompanyPages.MY_SHARES, (long) company.shares(self()));
        facts.put(CompanyPages.ACTING, company.id().equals(actor.id()) ? 1L : 0L);
        CompanySection.VoteView vote = companies.vote(company, self());
        facts.put(CompanyPages.VOTE_LEFT, vote == null ? 0L : Math.max(1L, vote.endsAt() - now));
        facts.put(CompanyPages.OWNER_AWAY, CompanySection.ownerAway(company, now) ? 1L : 0L);
        ShareViews.Facts listed = market().facts(company.id(), now);
        facts.put(SharePages.LISTED, listed == null ? 0L : 1L);
        if (listed != null) facts.put(SharePages.TOTAL, (long) listed.shares());
        if (listed != null && role == null) {
            facts.put(SharePages.LAST, listed.last());
            facts.put(SharePages.WORTH, listed.worth());
            return;
        }
        facts.put(CompanyPages.BALANCE, companies.balance(company));
        facts.put(CompanyPages.FREE, companies.free(company));
        facts.put(CompanyPages.OWED, company.owedTotal());
        facts.put(CompanyPages.STAFF, (long) company.staffCount());
        facts.put(CompanyPages.MAX_STAFF, (long) rules.mostStaff());
        long items = role == null ? 0L : companies.itemsLeft(company, self(), now);
        facts.put(CompanyPages.ITEMS_LEFT, items == Long.MAX_VALUE ? -1L : items);
        facts.put(CompanyPages.CREDITS_LEFT, role == CompanyRole.OWNER ? -1L
                : role == null ? 0L : companies.dailyCreditsLeft(company, self(), now));
        facts.put(CompanyPages.WORKER_ITEMS, (long) company.workerItems());
        facts.put(CompanyPages.MANAGER_CREDITS, company.managerCredits());
        facts.put(CompanyPages.WAGE_CAP, rules.wageCap());
        facts.put(CompanyPages.FOUNDING, CompanySection.founding(company, now) ? 1L : 0L);
    }

    private ShareMarket market() { return store().shareMarket(); }

    /** The Shares page: the way to the stock market, or the company's side of it. It leaves out pay and limits. */
    private HubPages.Built shares(Map<String, Long> facts, Company company, CompanyRole role, long now, int page) {
        facts.put(CompanyPages.ROLE, (long) role(role));
        facts.put(CompanyPages.LOGO, (long) company.logo().packed());
        facts.put(CompanyPages.FREE, companies().free(company));
        facts.put(SharePages.HELD, (long) company.shares(self()));
        ShareViews.Facts listed = market().facts(company.id(), now);
        boolean paused = market().paused();
        List<SharePages.OrderLine> orders = List.of();
        if (listed == null) SharePages.putBar(facts, market().bar(company.id(), now), company.totalShares(), paused);
        else {
            SharePages.putFacts(facts, listed, paused);
            facts.put(SharePages.BACK_MOST, listed.highestBuyBack());
            orders = SharePages.orders(market().own(company.id(), company.id(), now), now);
        }
        SharePages.putVote(facts, companies().vote(company, self()), now);
        String candidate = company.candidate() == null ? "" : name(company.candidate());
        return CompanyPages.build(new CompanyPages.CompanyView(view, company.id(), company.name(), candidate, facts,
                List.of(), List.of(), List.of(), List.of(), List.of(), orders), page);
    }

    private List<CompanyPages.Person> staff(Company company) {
        List<CompanyPages.Person> out = new ArrayList<>();
        for (UUID one : company.staff())
            out.add(new CompanyPages.Person(one, name(one), role(company.role(one)), company.wage(one),
                    company.shares(one), company.owed(one), server().getPlayerList().getPlayer(one) != null,
                    one.equals(self()), false, 0L));
        out.sort(Comparator.comparingInt((CompanyPages.Person one) -> -one.role())
                .thenComparing(CompanyPages.Person::name, String.CASE_INSENSITIVE_ORDER));
        return out;
    }

    private static long inviteLeft(Company.Invite invite, long now) {
        return Math.max(0L, invite.at() + CompanyRules.INVITE_DAYS * CompanyRules.DAY - now);
    }

    /** A player's name as the server knows it right now; empty when it does not. Never stored. */
    private String name(UUID id) { return KnownAccounts.name(server(), id); }

    long signature() {
        Company company = current();
        long now = now();
        // The first page lists several companies; every other one is about the company on screen alone.
        boolean all = company == null || view == HubAction.CompanyView.HOME || view == HubAction.CompanyView.FOUND;
        return Objects.hash(view, picked, actor.id(), CompanyWork.enabled(), company == null ? null : company.id(),
                all ? companies().revision() : companies().revision(company.id()), mine().size(),
                company == null ? 0L : companies().balance(company),
                view == HubAction.CompanyView.INVITE || view == HubAction.CompanyView.STAFF
                        ? server().getPlayerList().getPlayers().size() : 0,
                view == HubAction.CompanyView.FOUND || view == HubAction.CompanyView.HOME
                        ? NeroEconomyCommon.CURRENCY_PROVIDER.spendable(self()) : 0L,
                companies().invitesOf(self(), now).size(), all ? 0L : market().revision(company.id()),
                market().paused(),
                // The bar counts whole days, and prices get new limits every day.
                Math.floorDiv(now, CompanyRules.DAY), view != HubAction.CompanyView.SHARES || company == null ? 0L
                        : market().bar(company.id(), now).days());
    }

    // --- the calls ---------------------------------------------------------------------------

    void view(HubAction.CompanyView next) { view = next; }

    void pick(HubPages.RowRef row) {
        picked = KnownAccounts.parse(row.item());
        view = HubAction.CompanyView.OVERVIEW;
    }

    void act(boolean forCompany) {
        Company company = current();
        if (!forCompany) {
            actor.actFor(self());
            say("message.neroeconomy.company.act_self");
            return;
        }
        if (company == null || refused(company.may(self(), CompanyPermission.VIEW) ? CompanyResult.OK
                : CompanyResult.NOT_ALLOWED)) return;
        actor.actFor(company.id());
        say("message.neroeconomy.company.act_company", Component.literal(company.name()));
    }

    /** Says why not when companies are off or the call was refused. @return whether it was */
    private boolean refused(CompanyResult result) {
        CompanyResult shown = CompanyWork.enabled() ? result : CompanyResult.DISABLED;
        if (shown.ok()) return false;
        say(shown.key());
        return true;
    }

    /** The company on screen for a change; says so and returns null when there is none or companies are off. */
    private UUID target() {
        Company company = current();
        return refused(company == null ? CompanyResult.NO_COMPANY : CompanyResult.OK) || company == null ? null
                : company.id();
    }

    private void done(CompanyResult result, String key, Object... args) {
        if (!refused(result)) say(key, args);
    }

    void found(String name, int logo, long capital) {
        if (!atRegistry()) {
            say("message.neroeconomy.company.registry_only");
            return;
        }
        if (refused(CompanyResult.OK)) return;
        CompanySection.Founded founded = companies().found(self(), name, CompanyLogo.unpack(logo), capital,
                CompanyWork.rules(), UUID.randomUUID(), now());
        if (refused(founded.result())) return;
        picked = founded.company().id();
        view = HubAction.CompanyView.OVERVIEW;
        say("message.neroeconomy.company.founded", Component.literal(founded.company().name()));
    }

    void accept(HubPages.RowRef row, long capital) {
        if (refused(CompanyResult.OK)) return;
        UUID company = KnownAccounts.parse(row.item());
        if (refused(companies().accept(company, self(), capital, CompanyWork.rules(), now()))) return;
        picked = company;
        view = HubAction.CompanyView.OVERVIEW;
        Company joined = companies().get(company);
        say(joined != null && joined.role(self()) == CompanyRole.OWNER ? "message.neroeconomy.company.now_owner"
                : "message.neroeconomy.company.joined", Component.literal(joined == null ? "" : joined.name()));
    }

    void decline(HubPages.RowRef row) {
        if (refused(CompanyResult.OK)) return;
        done(companies().decline(KnownAccounts.parse(row.item()), self()), "message.neroeconomy.company.declined");
    }

    void invite(HubPages.RowRef row, String typed, boolean manager, boolean founder) {
        UUID company = target();
        if (company == null) return;
        UUID who = row != null ? KnownAccounts.parse(row.item()) : KnownAccounts.resolve(server(), typed);
        if (who == null) {
            say("command.neroeconomy.player_not_found");
            return;
        }
        invite(company, who, manager ? CompanyRole.MANAGER : CompanyRole.WORKER, founder,
                "message.neroeconomy.company.invited");
    }

    private void invite(UUID company, UUID who, CompanyRole role, boolean founder, String toThem) {
        if (refused(companies().invite(company, self(), who, role, founder, CompanyWork.rules(), now()))) return;
        say("message.neroeconomy.company.invite_sent");
        ServerPlayer there = server().getPlayerList().getPlayer(who);
        Company from = companies().get(company);
        if (there != null && from != null)
            there.sendSystemMessage(Component.translatable(toThem, Component.literal(from.name())));
    }

    void handOver(HubPages.RowRef row) {
        UUID company = target();
        if (company != null && store().shareMarket().isListed(company)) {
            // The shareholders of a listed company decide who owns it.
            callVote(row);
            return;
        }
        if (company != null) invite(company, KnownAccounts.parse(row.item()), CompanyRole.OWNER, false,
                "message.neroeconomy.company.hand_over");
    }

    void withdraw(HubPages.RowRef row) {
        UUID company = target();
        if (company != null) done(companies().withdrawInvite(company, self(), KnownAccounts.parse(row.item())),
                "message.neroeconomy.company.withdrawn");
    }

    void role(HubPages.RowRef row, boolean manager) {
        UUID company = target();
        if (company != null) done(companies().setRole(company, self(), KnownAccounts.parse(row.item()),
                manager ? CompanyRole.MANAGER : CompanyRole.WORKER), "message.neroeconomy.company.ok");
    }

    void wage(HubPages.RowRef row, long wage) {
        UUID company = target();
        if (company != null) done(companies().setWage(company, self(), KnownAccounts.parse(row.item()), wage,
                CompanyWork.rules()), "message.neroeconomy.company.ok");
    }

    void remove(HubPages.RowRef row) {
        UUID company = target();
        if (company != null) done(companies().remove(company, self(), KnownAccounts.parse(row.item())),
                "message.neroeconomy.company.ok");
    }

    void limits(int items, long credits) {
        UUID company = target();
        if (company != null) done(companies().setLimits(company, self(), items, credits), "message.neroeconomy.company.ok");
    }

    void rename(String name) {
        UUID company = target();
        if (company != null) done(companies().rename(company, self(), false, name, CompanyWork.rules()),
                "message.neroeconomy.company.ok");
    }

    void logo(int logo) {
        UUID company = target();
        if (company != null) done(companies().setLogo(company, self(), CompanyLogo.unpack(logo)),
                "message.neroeconomy.company.ok");
    }

    void payIn(long credits) {
        UUID company = target();
        if (company != null) done(companies().payIn(company, self(), credits, CompanyWork.rules()),
                "message.neroeconomy.company.paid_in", credits);
    }

    void share(long credits) {
        UUID company = target();
        if (company != null) done(companies().shareProfit(company, self(), credits, CompanyWork.rules()),
                "message.neroeconomy.company.shared", credits);
    }

    void callVote(HubPages.RowRef row) {
        UUID company = target();
        if (company != null) done(companies().callVote(company, self(), KnownAccounts.parse(row.item()),
                CompanyWork.rules(), now()), "message.neroeconomy.company.vote_called");
    }

    void vote(long vote, boolean yes) {
        UUID company = target();
        if (company != null) done(companies().castVote(company, self(), vote, yes), "message.neroeconomy.company.voted");
    }

    void leave() {
        UUID company = target();
        if (company == null || refused(companies().remove(company, self(), self()))) return;
        view = HubAction.CompanyView.HOME;
        say("message.neroeconomy.company.left");
    }

    void close() {
        UUID company = target();
        Company closing = company == null ? null : companies().get(company);
        if (closing != null && market().isListed(company) && closing.totalShares() > 0) {
            done(companies().callCloseVote(company, self(), CompanyWork.rules(), now()),
                    "message.neroeconomy.company.vote_called");
            return;
        }
        if (company == null || refused(companies().close(company, self(), false, CompanyWork.windUp(store())))) return;
        picked = null;
        view = HubAction.CompanyView.HOME;
        say("message.neroeconomy.company.closed");
    }

    // --- the stock market --------------------------------------------------------------------

    void list(int shares, long price) {
        UUID company = target();
        if (company == null || refused(market().list(company, self(), shares, price, now()))) return;
        CompanyWork.afterListing(store(), companies().get(company));
        say("message.neroeconomy.company.listed", shares, price);
    }

    void issueVote(int shares, long price) {
        UUID company = target();
        if (company != null) done(companies().callIssueVote(company, self(), shares, price, CompanyWork.rules(), now()),
                "message.neroeconomy.company.vote_called");
    }

    void buyBack(int shares, long price) {
        UUID company = target();
        if (company != null) done(market().buyBack(company, self(), shares, price, now()),
                "message.neroeconomy.company.order_placed");
    }

    void cancelOrder(HubPages.RowRef row) {
        // Not through target(): the company's own orders can be cancelled while companies are switched off.
        Company company = current();
        CompanyResult result = company == null ? CompanyResult.NO_COMPANY
                : market().cancel(company.id(), self(), Long.parseLong(row.item()), now());
        say(result.ok() ? "message.neroeconomy.company.order_cancelled" : result.key());
    }
}
