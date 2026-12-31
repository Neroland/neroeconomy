package za.co.neroland.neroeconomy.company;

/** Everything done for a company, with the lowest role that may do it. The one table of who may do what. */
public enum CompanyPermission {
    /** See the staff pages: shops, vault, jobs, books. */
    VIEW(CompanyRole.WORKER),
    /** Put goods into a company shop or the company vault. */
    STOCK(CompanyRole.WORKER),
    /** Take goods out of the company vault; a worker only within the daily limit. */
    TAKE_GOODS(CompanyRole.WORKER),
    /** Take a job that is open to staff only. */
    STAFF_JOB(CompanyRole.WORKER),
    /** Take goods out of a company shop by hand, set prices, hand over or remove a shop. */
    SHOP(CompanyRole.MANAGER),
    /** Post, change and cancel orders, Auto-Trader rules and jobs. Buying counts against the daily limit. */
    TRADE(CompanyRole.MANAGER),
    /** Invite and dismiss workers. */
    HIRE_WORKER(CompanyRole.MANAGER),
    /** Everything else: roles, wages, limits, profit share, name and logo, closing. */
    OWN(CompanyRole.OWNER);

    private final CompanyRole lowest;

    CompanyPermission(CompanyRole lowest) { this.lowest = lowest; }

    public boolean allows(CompanyRole role) { return role != null && role.atLeast(lowest); }
}
