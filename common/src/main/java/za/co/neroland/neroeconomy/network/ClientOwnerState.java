package za.co.neroland.neroeconomy.network;

/**
 * Client-only mailbox for the newest owner state of an open shop or Auto-Trader: one at most, taken
 * out by the screen and emptied when the screen closes.
 */
public final class ClientOwnerState {
    private static OwnerStatePayload latest;

    private ClientOwnerState() { }

    public static synchronized void accept(OwnerStatePayload value) { latest = value; }

    /** Takes the waiting state if it is addressed to {@code containerId}; null otherwise. */
    public static synchronized OwnerStatePayload poll(int containerId) {
        OwnerStatePayload value = latest;
        if (value == null || value.containerId() != containerId) return null;
        latest = null;
        return value;
    }

    public static synchronized void clear() { latest = null; }
}
