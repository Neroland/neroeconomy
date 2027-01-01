package za.co.neroland.neroeconomy.menu;

import java.util.List;
import java.util.UUID;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.neroeconomy.company.CompanyResult;
import za.co.neroland.neroeconomy.company.CompanyWork;
import za.co.neroland.neroeconomy.economy.EconomyHealth;
import za.co.neroland.neroeconomy.economy.EconomyStore;
import za.co.neroland.neroeconomy.network.HandOverPayload;
import za.co.neroland.neroeconomy.network.NeroEconomyNetwork;
import za.co.neroland.neroeconomy.network.OwnerStatePayload;
import za.co.neroland.neroeconomy.shop.OwnerAccess;

/**
 * The window of a block that belongs to a player or to a company: it tells its viewer whose the
 * block is, lets its owner hand it over, and lets staff who may only put goods in do just that.
 */
public abstract class OwnedBlockMenu extends AbstractContainerMenu {
    /** The owner state is looked at again this often, and sent only when it has changed. */
    private static final int STATE_TICKS = 10;

    private final Player viewer;
    private OwnerStatePayload sentOwner;
    private int ownerTicks;

    protected OwnedBlockMenu(MenuType<?> type, int id, Player viewer) {
        super(type, id);
        this.viewer = viewer;
    }

    /** Server side: the id the block belongs to, a player's or a company's; null for nobody. */
    protected abstract UUID ownerId();
    /** Whether the block is here, on the server; false for the client's copy of the menu. */
    protected abstract boolean onServer();
    /** Hands the block to {@code to}: a company, or the sender. */
    protected abstract CompanyResult handOver(ServerPlayer sender, UUID to);
    /** Said after the block changed hands, besides whose it is now. */
    protected void handedOver(ServerPlayer sender) { }

    /** What the viewer may do, as {@link OwnerAccess} bits. */
    protected abstract int access();
    public final boolean mayStock() { return (access() & OwnerAccess.STOCK) != 0; }
    public final boolean mayManage() { return (access() & OwnerAccess.MANAGE) != 0; }
    public final boolean mayRule() { return (access() & OwnerAccess.RULES) != 0; }
    public final boolean companyOwned() { return (access() & OwnerAccess.COMPANY) != 0; }
    public final boolean mayTakeBack() { return (access() & OwnerAccess.TAKE_BACK) != 0; }

    /** Server side: what {@code player} may do with the block right now. */
    protected final int accessOf(ServerPlayer player) {
        UUID owner = EconomyHealth.frozen() ? null : ownerId();
        return owner == null ? 0 : OwnerAccess.flags(EconomyStore.get(player.level().getServer()),
                CompanyWork.enabled(), owner, player.getUUID());
    }

    @Override public void broadcastChanges() {
        super.broadcastChanges();
        if (onServer() && (sentOwner == null || ++ownerTicks >= STATE_TICKS)) pushOwner();
    }

    private void pushOwner() {
        ownerTicks = 0;
        if (!(viewer instanceof ServerPlayer player) || EconomyHealth.frozen()) return;
        EconomyStore store = EconomyStore.get(player.level().getServer());
        UUID owner = ownerId();
        List<OwnerStatePayload.Target> targets = OwnerAccess.targets(store, CompanyWork.enabled(), owner,
                player.getUUID()).stream().map(one -> new OwnerStatePayload.Target(one.id(), one.name())).toList();
        OwnerStatePayload state = new OwnerStatePayload(containerId, OwnerAccess.companyName(store, owner), targets);
        if (state.equals(sentOwner)) return;
        sentOwner = state;
        NeroEconomyNetwork.sendToPlayer(player, state);
    }

    /** What the hand-over button sends; the shared intent guard has already passed. */
    public final void handOver(ServerPlayer sender, HandOverPayload intent) {
        if (sender != viewer || !onServer() || EconomyHealth.frozen()) return;
        EconomyStore store = EconomyStore.get(sender.level().getServer());
        if (!store.market().rememberRequest(sender.getUUID(), intent.requestId())) return;
        CompanyResult result = handOver(sender, intent.takeBack() ? sender.getUUID() : intent.company());
        if (result == CompanyResult.OK) {
            sender.sendSystemMessage(intent.takeBack() ? Component.translatable("message.neroeconomy.hand_over.you")
                    : Component.translatable("message.neroeconomy.hand_over.company",
                            OwnerAccess.companyName(store, intent.company())));
            handedOver(sender);
        } else sender.sendSystemMessage(Component.translatable(result.key()));
        pushOwner();
    }

    /**
     * The game only adds to a stack for somebody who may also pick it up. Staff who may put goods in but not
     * take them out could then never top up a slot, so that one click is handled here.
     */
    @Override public void clicked(int slotIndex, int buttonNum, ContainerInput input, Player player) {
        if (input == ContainerInput.PICKUP && slotIndex >= 0 && slotIndex < slots.size()) {
            Slot slot = slots.get(slotIndex);
            ItemStack carried = getCarried();
            if (slot.hasItem() && !carried.isEmpty() && !slot.mayPickup(player) && slot.mayPlace(carried)
                    && ItemStack.isSameItemSameComponents(slot.getItem(), carried)) {
                setCarried(slot.safeInsert(carried, buttonNum == 0 ? carried.getCount() : 1));
                return;
            }
        }
        super.clicked(slotIndex, buttonNum, input, player);
    }
}
