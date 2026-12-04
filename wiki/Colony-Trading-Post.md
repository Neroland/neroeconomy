# Colony Trading Post

Since 0.10.0 NeroEconomy ships a building for NeroColonies: the **Trading Post**, a market hall a colony can
build in three levels. While a colony has a finished Trading Post, it sells its export buffer on its own every
few colony cycles, so its owner no longer has to walk to the colony beacon and press **Sell**.

The Trading Post is **data only**. It adds no new block, item or recipe to NeroEconomy, and NeroEconomy does
not depend on NeroColonies: without NeroColonies 0.24.0 or newer the files are simply never read.

## The building

| Level | Size (W x D x H) | Stage | Terminals inside | Sells per sale |
| --- | --- | --- | --- | --- |
| Trading Post I | 9 x 7 x 5 | Settled | Trading Terminal, Market Board | up to 32 export items |
| Trading Post II | 11 x 9 x 5 | Growing | adds a Merchant Stall and a Bank Terminal | up to 64 export items |
| Trading Post III | 13 x 11 x 5 | Growing | adds a second Merchant Stall and an Exchange Terminal | up to 128 export items |

It is a Neroland Core hall (Nero Alloy walls, Starsteel trim and floor, Plasma Glass windows and a glass roof
ridge, Void Crystal floor lights) with its terminals along the back wall and its door on the south side. Each
level is an upgrade of the one before: the terminals already standing stay where they are, and the colony only
adds what is new.

The colony builds it like any other mod building: it starts only when the whole bill is in colony storage, and
the bill is Neroland Core blocks plus the NeroEconomy terminals that level adds. The terminals are the ordinary
NeroEconomy blocks. Each one opens the Economy Hub of whoever uses it, so anyone who may use blocks in the colony
can trade there with their own wallet, exactly as at a terminal they placed themselves. A Merchant Stall keeps
only which Merchant House it shows.

A Player Shop or an Auto-Trader is never part of the building: those have an owner, and a colony builder is not
one.

## Selling exports

A finished Trading Post makes the colony sell part of its export buffer on its own. The sale is NeroColonies'
own export sale, the same one the beacon's **Sell** button makes:

- it pays the colony's **owner**, and nobody else, whether the owner is online or not;
- it uses the same prices: a Merchant House bid where a House buys that item, otherwise the colony's export
  table;
- with NeroEconomy installed, the credits come out of the Reserve as a payout from NeroColonies with the
  reason `export_sale`, counted against the same daily budgets as a sale by hand
  (`siblingDailyBudget`, `siblingCallerDailyBudget` or the `nerocolonies` entry in `siblingCallerBudgets`,
  and `siblingPerPlayerDailyCap`; see [Public APIs and integrations](APIs-and-Integrations.md));
- goods leave the buffer only for credits that actually moved. If a payout is refused (a budget is spent, the
  Reserve is short, the economy is frozen) the goods stay in the buffer and the next sale tries again later.

How much one sale takes is the best finished level's figure in the table above; two Trading Posts sell no faster
than one. How often it sells is a NeroColonies setting (`exportAutoSaleIntervalCycles`, about every five minutes
by default), and NeroColonies' `exportAutoSale` turns automatic selling off. The Trading Post adds convenience,
not income: it sells at the same prices as the Sell button and nothing the Sell button would not.

Without a currency provider nothing is sold, by hand or on its own.

## Privacy

The Trading Post stores nothing. NeroEconomy writes the same ledger row a sale by hand writes, and nothing else;
NeroColonies remembers when a colony last sold on its own in memory only. See
[Privacy, history, export and erasure](Privacy-and-Erasure.md).

## For pack makers

The blueprints are under `data/neroeconomy/nerocolonies/blueprints/` and the selling rule under
`data/neroeconomy/nerocolonies/export_sales/trading_post.json` (`items_per_sale` per level). A data pack can
replace either file; NeroColonies checks them when it loads them and drops a file that breaks its rules, with the
reason in its log.
