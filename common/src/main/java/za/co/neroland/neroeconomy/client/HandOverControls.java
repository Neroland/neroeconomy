package za.co.neroland.neroeconomy.client;

import java.util.UUID;
import java.util.function.Consumer;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;

import za.co.neroland.neroeconomy.menu.OwnedBlockMenu;
import za.co.neroland.neroeconomy.network.ClientOwnerState;
import za.co.neroland.neroeconomy.network.HandOverPayload;
import za.co.neroland.neroeconomy.network.NeroEconomyNetwork;
import za.co.neroland.neroeconomy.network.OwnerStatePayload;

/**
 * The hand-over buttons a Player Shop and an Auto-Trader share: one opens them, one picks the
 * company, and one hands over on its second press. A company's owner gets the block back the same
 * way. Buttons only ask; the server checks the role and does it.
 */
final class HandOverControls {
    private final OwnedBlockMenu menu;
    private final Button open;
    private final Button target;
    private final Button confirm;
    private OwnerStatePayload state = OwnerStatePayload.none();
    private boolean shown;
    private boolean armed;
    private int chosen;

    /** What the last screen showed is kept by the screen; positions are on screen, not in the panel. */
    HandOverControls(OwnedBlockMenu menu, Consumer<Button> add, int[] openAt, int[] targetAt, int[] confirmAt,
            HandOverControls before) {
        this.menu = menu;
        if (before != null) {
            this.state = before.state;
            this.shown = before.shown;
            this.chosen = before.chosen;
        }
        this.open = button(openAt, () -> {
            this.shown = !this.shown;
            this.armed = false;
        }, "gui.neroeconomy.hand_over.open.tooltip");
        this.target = button(targetAt, () -> {
            this.chosen++;
            this.armed = false;
        }, "gui.neroeconomy.hand_over.target.tooltip");
        this.confirm = button(confirmAt, this::press, "gui.neroeconomy.hand_over.confirm.tooltip");
        add.accept(this.open);
        add.accept(this.target);
        add.accept(this.confirm);
        tick();
    }

    private static Button button(int[] at, Runnable press, String tooltip) {
        return Button.builder(Component.empty(), ignored -> press.run()).bounds(at[0], at[1], at[2], at[3])
                .tooltip(Tooltip.create(Component.translatable(tooltip))).build();
    }

    private OwnerStatePayload.Target picked() {
        return this.state.targets().isEmpty() ? null
                : this.state.targets().get(Math.floorMod(this.chosen, this.state.targets().size()));
    }

    private void press() {
        if (!this.armed) {
            this.armed = true;
            return;
        }
        this.armed = false;
        OwnerStatePayload.Target to = picked();
        boolean back = this.menu.companyOwned();
        if (!back && to == null) return;
        this.shown = false;
        UUID none = new UUID(0L, 0L);
        NeroEconomyNetwork.sendToServer(new HandOverPayload(this.menu.containerId, UUID.randomUUID(), back,
                back ? none : to.id()));
    }

    void tick() {
        OwnerStatePayload arrived = ClientOwnerState.poll(this.menu.containerId);
        if (arrived != null) {
            this.state = arrived;
            this.armed = false;
        }
        boolean back = this.menu.companyOwned();
        boolean possible = back ? this.menu.mayTakeBack() : this.menu.mayManage() && picked() != null;
        if (!possible) this.shown = false;
        if (!this.shown) this.armed = false;
        GuiCompat.show(this.open, possible);
        this.open.setMessage(Component.translatable(this.shown ? "gui.neroeconomy.hand_over.close"
                : back ? "gui.neroeconomy.hand_over.take_back" : "gui.neroeconomy.hand_over.open"));
        GuiCompat.show(this.target, this.shown);
        this.target.active = !back && this.state.targets().size() > 1;
        this.target.setMessage(back || picked() == null ? Component.translatable("gui.neroeconomy.hand_over.you")
                : Component.literal(picked().name()));
        GuiCompat.show(this.confirm, this.shown);
        this.confirm.setMessage(Component.translatable(this.armed ? "gui.neroeconomy.hand_over.sure"
                : "gui.neroeconomy.hand_over.confirm"));
    }

    /** Whether the buttons stand where the screen usually shows something else. */
    boolean shown() { return this.shown; }
    /** The owning company's name, or empty. */
    String company() { return this.state.company(); }

    static void closed() { ClientOwnerState.clear(); }
}
