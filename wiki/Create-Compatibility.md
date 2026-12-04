# Create Compatibility

Since 0.11.0, NeroEconomy ships optional data for [Create](https://github.com/Creators-of-Create/Create): a block tag
that tells Create's contraptions (mechanical pistons, bearings, gantries, rope pulleys, carts and the like) which
NeroEconomy blocks they must leave where they are.

It is **data only**. NeroEconomy has no dependency on Create, adds no block, item or recipe for it, and changes
nothing when Create is not installed: the tag lives in Create's own namespace and is only read by Create.

## Which Create versions

Create ships for Minecraft 1.20.1 (Forge, and Create Fabric) and Minecraft 1.21.1 (NeoForge). The tag is in every
NeroEconomy build, so it takes effect wherever Create itself is installed; on every other Minecraft line it is simply
unused.

## Blocks a contraption will not move

A contraption lifts a block out of the world and puts it back somewhere else with a copy of its saved data. A Player
Shop and an Auto-Trader are known to the economy by their position: the server-wide ownership index records who owns
the shop or trader at that spot, and a shop's escrowed stock and listing are filed under the same location. A moved
copy would keep its saved slots but not its owner, listing or escrow, and the old spot would keep a claim with nothing
there; that could let someone take over a shop, or sell or refund the same stock twice. These blocks are in
`create:non_movable`, so Create will not move them:

| Block | Why it stays put |
| --- | --- |
| Player Shop | Ownership and the escrowed listing are filed under the shop's position; moving it would split the shop from its owner and its stock. |
| Auto-Trader | Its owner and trade rule are filed under its position; a moved one would have no owner and leave a stale claim behind. |

Everything else moves with a contraption as normal: the Bank, Trading and Exchange Terminals, the Market Board and the
Merchant Stall store nothing about a player or a sale (a stall only remembers its Merchant House), so they open the
same screens wherever they stand.

## Moving one anyway

Break the block and place it again where you want it, the same as without Create. Breaking a Player Shop or an
Auto-Trader settles it as described on [Player Shops](Player-Shops.md) and [Auto-trading](Auto-Trading.md); place a
new one where you want it and set it up again.

## For pack makers

The tag file is `data/create/tags/block/non_movable.json` with `"replace": false`, so a data pack can add to it.
Removing a NeroEconomy block from it is not supported: the reasons above still apply.
