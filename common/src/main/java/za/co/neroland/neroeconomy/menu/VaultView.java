package za.co.neroland.neroeconomy.menu;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.NonNullList;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.neroeconomy.NeroEconomyCommon;
import za.co.neroland.neroeconomy.api.AccountId;
import za.co.neroland.neroeconomy.api.CompanyAccountId;
import za.co.neroland.neroeconomy.company.Company;
import za.co.neroland.neroeconomy.company.CompanyPermission;
import za.co.neroland.neroeconomy.company.CompanyWork;
import za.co.neroland.neroeconomy.economy.EconomyHealth;
import za.co.neroland.neroeconomy.economy.EconomyStore;
import za.co.neroland.neroeconomy.goods.GoodsSection;
import za.co.neroland.neroeconomy.goods.Lot;
import za.co.neroland.neroeconomy.goods.GoodsSource;
import za.co.neroland.neroeconomy.market.MarketSavedData;
import za.co.neroland.neroeconomy.vault.VaultSection;
import za.co.neroland.neroeconomy.vault.VaultSlotRule;
import za.co.neroland.neroeconomy.vault.VaultStacks;
import za.co.neroland.neroeconomy.vault.VaultWindow;

/**
 * One player's vault as the container behind an open {@link VaultMenu}: a live view of the vault
 * section, server side only.
 *
 * <p>The game's own container code moves stacks between slots, the cursor and the inventory, and
 * it changes stacks in place, so the slots here are ordinary item stacks it is free to work on.
 * What keeps the store and the slots the same thing is the order of three steps around every
 * click, all on the server thread and in one call:
 * <ol>
 *   <li>{@link #refresh} — if the vault changed since the slots were filled (a delivery arrived),
 *       the slots are filled again from the store, so a click never acts on a stale picture;</li>
 *   <li>the game handles the click against the slots;</li>
 *   <li>{@link #commit} — the slots are read back as lots and written to the store as the vault's
 *       new contents, hidden stacks move into slots that became empty, and the prompt save is
 *       asked for, because goods crossed between the store and a live inventory.</li>
 * </ol>
 * Between clicks the slots and the store are therefore always equal, which is why a carried stack,
 * a death, a disconnect or a closed screen needs no special handling: none of them touches a slot.
 *
 * <p>Nothing is ever dropped by this class. A stack that reached a slot it may not be in — past
 * the cap, or goods that may not be traded — is put back into the player's inventory.
 */
final class VaultView implements Container {
    private final EconomyStore store;
    private final ServerPlayer player;
    private final AccountId account;
    private final UUID owner;
    private final boolean company;
    /** What this player has taken out of a company's vault through this window, kind by kind. */
    private final Map<Lot.Key, Long> taken = new HashMap<>();
    private final NonNullList<ItemStack> slots = NonNullList.withSize(VaultMenu.SLOTS, ItemStack.EMPTY);
    /** What each slot held, as a lot, when the slots and the store last agreed. */
    private final Lot[] agreed = new Lot[VaultMenu.SLOTS];
    private VaultWindow window;
    private long revision = -1L;
    private int active;
    private boolean touched;

    /** {@code owner} is the player, or a company the caller has asked for. */
    VaultView(EconomyStore store, ServerPlayer player, UUID owner) {
        this.store = store;
        this.player = player;
        this.account = za.co.neroland.neroeconomy.trade.Accounts.of(owner);
        this.owner = owner;
        this.company = CompanyAccountId.isCompany(owner);
        load();
    }

    // --- what the menu asks ------------------------------------------------------------------

    /** Slots a stack may be put in: the vault cap. */
    int active() { return active; }

    /** Stacks of the vault that are not in any slot. */
    int hidden() { return window.hiddenCount(); }

    /**
     * Whether the player may put this stack into the vault at all. Never from a creative-mode or
     * spectator inventory: the vault is part of the economy, and goods in it can be sold.
     */
    boolean accepts(ItemStack stack) {
        return !EconomyHealth.frozen() && GoodsSource.allowed(player)
                && MarketSavedData.tradeable(stack, player.registryAccess());
    }

    // --- a company's vault --------------------------------------------------------------------

    /** Whether the player may still use this vault: always their own, a company's while they work there. */
    private boolean mayUse() {
        return !company || CompanyWork.enabled() && store.companies().may(owner, player.getUUID(), CompanyPermission.VIEW);
    }

    /** How many items may still be taken out today; {@link Long#MAX_VALUE} when there is no limit. */
    long left() {
        if (!company) return Long.MAX_VALUE;
        Company one = store.companies().get(owner);
        return one == null ? 0L : store.companies().itemsLeft(one, player.getUUID(), now());
    }

    private static long now() { return NeroEconomyCommon.CURRENCY_PROVIDER.now(); }

    /**
     * Counts what a click took out against the player's daily limit, each kind of goods by itself, so that a
     * swap of one thing for another counts in full. Goods put back are given back to the limit, up to what this
     * window saw the player take.
     */
    private void settleLimit(Lot[] now) {
        Company one = store.companies().get(owner);
        if (one == null) return;
        for (Map.Entry<Lot.Key, Long> entry : changes(now).entrySet()) {
            long amount = entry.getValue();
            if (amount < 0L) {
                store.companies().tookItems(one, player.getUUID(), (int) Math.min(Integer.MAX_VALUE, -amount), now());
                taken.merge(entry.getKey(), -amount, Long::sum);
            } else if (amount > 0L) {
                long back = Math.min(amount, taken.getOrDefault(entry.getKey(), 0L));
                if (back <= 0L) continue;
                store.companies().putBackItems(one, player.getUUID(), (int) Math.min(Integer.MAX_VALUE, back), now());
                taken.merge(entry.getKey(), -back, Long::sum);
            }
        }
    }

    /** What the slots gained and lost since they last agreed with the store, kind by kind. */
    private Map<Lot.Key, Long> changes(Lot[] now) {
        Map<Lot.Key, Long> change = new HashMap<>();
        for (Lot lot : now) if (lot != null) change.merge(lot.key(), (long) lot.count(), Long::sum);
        for (Lot lot : agreed) if (lot != null) change.merge(lot.key(), (long) -lot.count(), Long::sum);
        return change;
    }

    // --- keeping the slots and the store the same --------------------------------------------

    /**
     * Before every click and once a tick while open: first commits a change no click accounted
     * for, then fills the slots again if the vault, or the cap, changed since they were last filled.
     */
    void refresh() {
        if (touched) commit();
        if (store.vault().revision(account) != revision || Math.min(VaultMenu.SLOTS, VaultStacks.cap(owner)) != active)
            load();
    }

    private void load() {
        GoodsSection goods = store.goods();
        active = Math.min(VaultMenu.SLOTS, VaultStacks.cap(owner));
        window = VaultWindow.open(store.vault().stacks(account), active, goods::showable);
        for (int slot = 0; slot < VaultMenu.SLOTS; slot++) {
            Lot lot = window.slot(slot);
            agreed[slot] = lot;
            slots.set(slot, lot == null ? ItemStack.EMPTY : goods.stackOf(lot));
        }
        revision = store.vault().revision(account);
        touched = false;
    }

    /**
     * Writes the slots to the store. Called after every click, and before the slots are refilled
     * whenever something changed them outside a click.
     */
    void commit() {
        touched = false;
        if (EconomyHealth.frozen()) return;
        GoodsSection goods = store.goods();
        VaultSection vault = store.vault();
        Lot[] now = new Lot[VaultMenu.SLOTS];
        for (int slot = 0; slot < VaultMenu.SLOTS; slot++) now[slot] = lotIn(slot, goods);
        if (company) settleLimit(now);
        if (vault.revision(account) != revision) {
            // The vault changed underneath the slots without a refresh in between, which no click
            // can cause. The slots are not written over it: only what they gained or lost is applied.
            applyDifference(now, vault, goods);
            load();
            return;
        }
        for (int slot = 0; slot < active; slot++) window.set(slot, now[slot]);
        // Stacks that did not fit on the screen move into the slots that have become free.
        for (int slot : window.surface(goods::showable)) {
            now[slot] = window.slot(slot);
            slots.set(slot, goods.stackOf(now[slot]));
        }
        vault.replaceAll(account, window.contents());
        System.arraycopy(now, 0, agreed, 0, now.length);
        revision = vault.revision(account);
    }

    /**
     * The lot a slot holds now. A stack that may not be here — in a slot past the cap, or new goods
     * that may not be traded — is handed back to the player and the slot is left empty.
     */
    private Lot lotIn(int slot, GoodsSection goods) {
        ItemStack stack = slots.get(slot);
        if (stack.isEmpty()) {
            if (stack != ItemStack.EMPTY) slots.set(slot, ItemStack.EMPTY);
            return null;
        }
        Lot before = agreed[slot];
        Lot seen = goods.peekLot(stack);
        // The goods that were already here may stay, in whatever quantity is left of them. A slot whose
        // count grew holds new goods too, and those are asked the same question as a new stack.
        if (slot < active && before != null && seen != null && seen.sameGoods(before)) {
            int stay = VaultSlotRule.mayStay(before.count(), seen.count(),
                    seen.count() <= before.count() || accepts(stack));
            if (stay == seen.count()) return seen;
            VaultStacks.handBack(player, stack.split(seen.count() - stay));
            return seen.withCount(stay);
        }
        if (slot < active && accepts(stack)) {
            Lot lot = goods.lotOf(stack);
            if (lot != null) return lot;
        }
        slots.set(slot, ItemStack.EMPTY);
        VaultStacks.handBack(player, stack);
        return null;
    }

    /** Applies what the slots gained and lost since they last agreed with the store, kind by kind. */
    private void applyDifference(Lot[] now, VaultSection vault, GoodsSection goods) {
        Map<Lot.Key, Long> change = changes(now);
        long missing = 0L;
        for (Map.Entry<Lot.Key, Long> entry : change.entrySet()) {
            Lot.Key key = entry.getKey();
            long amount = entry.getValue();
            if (amount < 0L) missing += -amount - vault.withdraw(account, key.item(), key.payload(), -amount);
            for (long left = amount; left > 0L; left -= Integer.MAX_VALUE)
                vault.deliver(account, List.of(new Lot(key.item(), (int) Math.min(left, Integer.MAX_VALUE),
                        key.payload())), VaultStacks.cap(owner), VaultStacks.hardBound(owner), goods.limits());
        }
        if (missing > 0L) NeroEconomyCommon.LOGGER.warn("[NeroEconomy] A vault screen and the vault behind it "
                + "disagreed and could not be reconciled exactly; {} items were taken out that the vault no "
                + "longer held.", missing);
    }

    // --- Container ---------------------------------------------------------------------------

    @Override public int getContainerSize() { return VaultMenu.SLOTS; }

    @Override public boolean isEmpty() {
        for (ItemStack stack : slots) if (!stack.isEmpty()) return false;
        return true;
    }

    @Override public ItemStack getItem(int slot) {
        return slot < 0 || slot >= VaultMenu.SLOTS ? ItemStack.EMPTY : slots.get(slot);
    }

    @Override public ItemStack removeItem(int slot, int count) {
        ItemStack removed = ContainerHelper.removeItem(slots, slot, count);
        if (!removed.isEmpty()) touched = true;
        return removed;
    }

    @Override public ItemStack removeItemNoUpdate(int slot) {
        ItemStack removed = ContainerHelper.takeItem(slots, slot);
        if (!removed.isEmpty()) touched = true;
        return removed;
    }

    @Override public void setItem(int slot, ItemStack stack) {
        if (slot < 0 || slot >= VaultMenu.SLOTS) return;
        slots.set(slot, stack);
        touched = true;
    }

    @Override public void setChanged() { touched = true; }

    @Override public boolean stillValid(Player user) { return user == player && !EconomyHealth.frozen() && mayUse(); }

    @Override public boolean canPlaceItem(int slot, ItemStack stack) { return slot < active && accepts(stack); }

    /** A vault is never emptied wholesale: nothing may destroy what it holds. */
    @Override public void clearContent() { }
}
