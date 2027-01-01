package za.co.neroland.neroeconomy.company;

/** What somebody is in a company. Stored by name; constants are only ever appended. */
public enum CompanyRole {
    WORKER, MANAGER, OWNER;

    /** Whether this role is at least {@code other}: an owner may do whatever a manager may, and so on. */
    public boolean atLeast(CompanyRole other) { return ordinal() >= other.ordinal(); }

    public String key() { return "gui.neroeconomy.company.role." + name().toLowerCase(java.util.Locale.ROOT); }

    static CompanyRole parse(String name) {
        for (CompanyRole role : values()) if (role.name().equals(name)) return role;
        return WORKER;
    }
}
