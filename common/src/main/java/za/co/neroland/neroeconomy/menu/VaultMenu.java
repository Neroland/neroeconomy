package za.co.neroland.neroeconomy.menu;

import java.util.UUID;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import za.co.neroland.neroeconomy.economy.EconomyHealth;
import za.co.neroland.neroeconomy.economy.EconomyStore;
import za.co.neroland.neroeconomy.hub.HubOpener;
import za.co.neroland.neroeconomy.hub.HubTab;
import za.co.neroland.neroeconomy.network.IntentGuard;
import za.co.neroland.neroeconomy.network.RateLimiter;
import za.co.neroland.neroeconomy.registry.ModMenuTypes;
import za.co.neroland.neroeconomy.vault.VaultSlotRule;

/**
 * The vault screen's menu: a chest-style grid over the player's own vault, plus their inventory.
 * It is opened by the server from the Bank Terminal, for the player standing at it, and it stays
 * valid only while they stay there.
 *
 * <p>The grid always has {@link #SLOTS} slots so the screen has one layout; the first
 * {@code vaultStacks} of them can be used and the rest are switched off. A vault that holds more
 * stacks than fit is still fully reachable: stacks that are not on screen move into slots as they
 * become empty.
 *
 * <p><b>Putting in</b> follows the vault's rules: only goods that may be traded, only into the
 * usable slots, and not at all while the vault holds more stacks than its cap — a new stack needs
 * the vault to be under the cap, topping up a stack needs it to be at or under. <b>Taking out</b>
 * always works. Every click is settled against the store before the next one is looked at (see
 * {@link VaultView}), so shift-click, dragging, number-key swaps, double-click collect and
 * dropping all end with the vault and the screen equal.
 */
public final class VaultMenu extends AbstractContainerMenu implements TerminalAnchored {
    public static final int COLUMNS = 9;
    public static final int ROWS = 6;
    public static final int SLOTS = COLUMNS * ROWS;
    /** Top-left of the grid and of the player inventory; the screen's panel is painted to match. */
    public static final int GRID_X = 8;
    public static final int GRID_Y = 18;
    public static final int INVENTORY_Y = 153;
    public static final int HOTBAR_Y = 211;
    // Data slots: how many grid slots can be used, and how many stacks are not on screen.
    private static final int CAP_SLOT = 0;
    private static final int HIDDEN_SLOT = 1;
    /** Items the player may still take out today, or -1 when there is no limit. */
    private static final int LEFT_SLOT = 2;
    private static final int DATA_COUNT = 3;

    private final Container grid;
    /** The live view of the store; null on the client, which only mirrors what it is sent. */
    private final VaultView view;
    private final ContainerData data;
    private final BlockEntity terminal;
    /** Whose vault this is, server side; the hub opens for the same account again. */
    private UUID actor;

    /** Client side: a plain container the server's slot updates are written into. */
    public VaultMenu(int id, Inventory inventory) {
        this(id, inventory, (VaultView) null, null);
    }

    /** Server side: {@code owner}'s vault (the player's own, or their company's), opened at {@code terminal}. */
    public VaultMenu(int id, Inventory inventory, ServerPlayer player, UUID owner, BlockEntity terminal) {
        this(id, inventory, new VaultView(EconomyStore.get(player.level().getServer()), player, owner), terminal);
        this.actor = owner;
    }

    @SuppressWarnings("this-escape")
    private VaultMenu(int id, Inventory inventory, VaultView view, BlockEntity terminal) {
        super(ModMenuTypes.VAULT.get(), id);
        this.view = view;
        this.terminal = terminal;
        this.grid = view != null ? view : new SimpleContainer(SLOTS);
        this.data = view != null ? new ViewData(view) : new SimpleContainerData(DATA_COUNT);
        checkContainerSize(grid, SLOTS);
        checkContainerDataCount(data, DATA_COUNT);
        addDataSlots(data);
        for (int row = 0; row < ROWS; row++) for (int col = 0; col < COLUMNS; col++)
            addSlot(new VaultSlot(grid, col + row * COLUMNS, GRID_X + col * 18, GRID_Y + row * 18));
        for (int row = 0; row < 3; row++) for (int col = 0; col < COLUMNS; col++)
            //? if >=26.4 {
            addSlot(new Slot(inventory, col + row * COLUMNS + 9, GRID_X + col * 18, INVENTORY_Y + row * 18,
                    Slot.Section.INVENTORY));
            //?} else {
            /*addSlot(new Slot(inventory, col + row * COLUMNS + 9, GRID_X + col * 18, INVENTORY_Y + row * 18));
            *///?}
        //? if >=26.4 {
        for (int col = 0; col < COLUMNS; col++) addSlot(new Slot(inventory, col, GRID_X + col * 18, HOTBAR_Y,
                Slot.Section.HOTBAR));
        //?} else {
        /*for (int col = 0; col < COLUMNS; col++) addSlot(new Slot(inventory, col, GRID_X + col * 18, HOTBAR_Y));
        *///?}
    }

    /** Menu button: back to the Economy Hub, on its Vault tab, at the same terminal. */
    public static final int BACK_BUTTON = 0;

    @Override public boolean clickMenuButton(Player player, int id) {
        if (id != BACK_BUTTON || !(player instanceof ServerPlayer opener) || terminal == null
                || !IntentGuard.button(player, this, RateLimiter.Budget.QUERY)) return false;
        HubOpener.open(opener, terminal, HubTab.VAULT, actor);
        return true;
    }

    /** The Bank Terminal the vault was opened at: a player looking at their vault is still at it. */
    @Override public BlockEntity terminalAnchor() { return terminal; }

    // --- what the screen shows ---------------------------------------------------------------

    /** How many grid slots can be used: {@code vaultStacks}. All of them until the server has said. */
    public int cap() {
        int cap = data.get(CAP_SLOT);
        return cap <= 0 ? SLOTS : Math.min(SLOTS, cap);
    }

    /** Stacks of the vault that are not on screen. */
    public int hidden() { return Math.max(0, data.get(HIDDEN_SLOT)); }

    /** Every stack of the vault: the ones in the grid plus the ones not on screen. */
    public int stackCount() {
        int shown = 0;
        for (int slot = 0; slot < SLOTS; slot++) if (!grid.getItem(slot).isEmpty()) shown++;
        return shown + hidden();
    }

    /** Whether the vault holds more stacks than its cap, so that nothing can be put in. */
    public boolean overCap() { return stackCount() > cap(); }

    /** Items the player may still take out today; a very large number when there is no limit. */
    public int left() {
        int left = data.get(LEFT_SLOT);
        return left < 0 ? Integer.MAX_VALUE : left;
    }

    /** Whether this player may take only so many items a day out of this vault. */
    public boolean limited() { return view != null ? view.left() != Long.MAX_VALUE : data.get(LEFT_SLOT) > 0 || zeroLeft(); }

    /** Nothing may be taken out any more. The slot reads 0 until the server has said anything, too. */
    private boolean zeroLeft() { return data.get(LEFT_SLOT) == 0 && data.get(CAP_SLOT) > 0; }

    /** Whether the whole stack of a grid slot may be taken out now. */
    private boolean mayTake(ItemStack held) {
        if (view != null) return held.getCount() <= view.left();
        return !limited() || held.getCount() <= left();
    }

    @Override public boolean canTakeItemForPickAll(ItemStack carried, Slot target) {
        // Gathering with a double click takes from many slots at once, which a daily limit cannot follow.
        return !(target instanceof VaultSlot && limited()) && super.canTakeItemForPickAll(carried, target);
    }

    // --- the rules of putting in -------------------------------------------------------------

    /** Whether {@code stack} may go into the grid slot {@code slot}, which holds {@code held}. */
    private boolean mayPlace(int slot, ItemStack held, ItemStack stack) {
        int cap = cap();
        if (slot >= cap) return false;
        int stacks = stackCount();
        // A new stack needs the vault to be under its cap; topping one up, or swapping, needs it not over.
        if (held.isEmpty() ? stacks >= cap : stacks > cap) return false;
        // The client cannot judge the size cap; the server has the last word and corrects it.
        return view == null || view.accepts(stack);
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (slot == null || !slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack before = stack.copy();
        if (index < SLOTS) {
            // Out of the vault: always allowed, into the inventory from the hotbar end, as a chest does.
            if (!moveItemStackTo(stack, SLOTS, slots.size(), true)) return ItemStack.EMPTY;
        } else {
            // Into the vault: the merge below does not ask the slots, so the rules are asked here.
            if (overCap() || (view != null && !view.accepts(stack))) return ItemStack.EMPTY;
            if (!moveItemStackTo(stack, 0, cap(), false)) return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        return before;
    }

    // --- keeping the store and the slots the same --------------------------------------------

    @Override public void clicked(int slotIndex, int buttonNum, ContainerInput containerInput, Player player) {
        if (view == null) {
            if (!takePart(slotIndex, buttonNum, containerInput))
                super.clicked(slotIndex, buttonNum, containerInput, player);
            return;
        }
        // A delivery that arrived since the last click is on screen before this click is judged.
        view.refresh();
        try {
            if (!takePart(slotIndex, buttonNum, containerInput))
                super.clicked(slotIndex, buttonNum, containerInput, player);
        } finally {
            view.commit();
        }
    }

    /**
     * A click on a stack larger than what the player may still take out today takes the part that is left.
     * The slot itself refuses such a stack, so without this a full stack could never be used.
     *
     * @return whether the click was such a one and is done
     */
    private boolean takePart(int slotIndex, int button, ContainerInput input) {
        if (slotIndex < 0 || slotIndex >= SLOTS || !limited()) return false;
        Slot slot = slots.get(slotIndex);
        ItemStack held = slot.getItem();
        int left = view == null ? left() : (int) Math.min(Integer.MAX_VALUE, view.left());
        if (held.isEmpty() || held.getCount() <= left) return false;
        int take = input == ContainerInput.PICKUP ? VaultSlotRule.pickUp(held.getCount(), button == 1, left)
                : input == ContainerInput.QUICK_MOVE ? left : 0;
        if (take <= 0 || (input == ContainerInput.PICKUP && !getCarried().isEmpty())) return false;
        ItemStack part = held.copyWithCount(take);
        if (input == ContainerInput.PICKUP) setCarried(part);
        else {
            moveItemStackTo(part, SLOTS, slots.size(), true);
            take -= part.getCount();
        }
        if (take > 0) slot.setByPlayer(held.copyWithCount(held.getCount() - take));
        return true;
    }

    @Override public void broadcastChanges() {
        if (view != null) view.refresh();
        super.broadcastChanges();
    }

    @Override public void removed(Player player) {
        super.removed(player);
        if (view != null) view.refresh();
    }

    @Override public boolean stillValid(Player player) {
        if (view == null) return true;
        return !EconomyHealth.frozen() && view.stillValid(player) && IntentGuard.anchored(player, terminal);
    }

    /** A grid slot: usable up to the cap, and only for goods the vault accepts. */
    private final class VaultSlot extends Slot {
        //? if >=26.4 {
        VaultSlot(Container container, int slot, int x, int y) { super(container, slot, x, y,
                Slot.Section.CONTAINER); }
        //?} else {
        /*VaultSlot(Container container, int slot, int x, int y) { super(container, slot, x, y); }
        *///?}

        @Override public boolean mayPlace(ItemStack stack) {
            return VaultMenu.this.mayPlace(getContainerSlot(), getItem(), stack);
        }

        @Override public boolean mayPickup(Player player) { return mayTake(getItem()); }

        /** Slots past the cap are not drawn and cannot be hovered. */
        @Override public boolean isActive() { return getContainerSlot() < cap(); }
    }

    private static final class ViewData implements ContainerData {
        private final VaultView view;
        ViewData(VaultView view) { this.view = view; }
        @Override public int get(int index) {
            // A data slot travels as a short; a count past that is shown as the largest it can carry.
            if (index == CAP_SLOT) return view.active();
            if (index == HIDDEN_SLOT) return Math.min(Short.MAX_VALUE, view.hidden());
            if (index == LEFT_SLOT) return view.left() == Long.MAX_VALUE ? -1
                    : (int) Math.min(Short.MAX_VALUE, view.left());
            return 0;
        }
        @Override public void set(int index, int value) { }
        @Override public int getCount() { return DATA_COUNT; }
    }
}
