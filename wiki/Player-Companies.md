# Player companies

A **company** is a business you run with other players. It has its own balance, its own vault, its own shops and its
own books. The founders put in the money, staff do the work and earn a wage, and everybody with shares gets a part of
the profit.

The companies on the [exchange](Exchange-and-Investing.md) are something else: they belong to the server, and you only
invest in them.

## Founding a company

You need a **Company Registry**. It is crafted from a Bank Terminal:

| | | |
| :---: | :---: | :---: |
| Gold Ingot | Book and Quill | Gold Ingot |
| Paper | Bank Terminal | Paper |
| Iron Ingot | Iron Ingot | Iron Ingot |

![A Company Registry](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/company_registry.png)

Use the block, press **Found a company** and fill in the page:

- **A name** of 3 to 24 characters: letters, digits, spaces and the signs `'` `&` `.` `-`. Two companies cannot share a
  name. Everybody can read it on the company's shops, so keep your real name and other personal details out of it.
- **A logo**, put together from a symbol, a colour and a background.
- **The money you put in**, at least 2,000 credits. It becomes the company's first balance.

Founding also costs a fee of 1,000 credits, which goes to the [Reserve](Autonomous-Economy.md). Starting credits that
are still locked cannot be used; see [Fair play](Fair-Play.md). You can own one company and work for three, your own
included.

![Founding a company](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/company_founding.png)

After that you need the block no more: the **Company** tab of the Economy Hub is at every terminal, and
`/eco hub company` opens it from anywhere.

### Founding with friends

For seven days after founding, the owner can invite other players as **founders**. A founder puts in credits of their
own when they accept, and joins as a worker or as a manager. The 1,000 shares of the company are then split by what each
founder put in, and everybody who put something in holds at least one.

The founding period ends early when the owner shares out profit for the first time, or when the company goes on the
[share market](Company-Shares.md). After it, the shares stay as they are. Anyone may still pay credits in on the Info page, but
that is a gift: it brings no shares.

## Roles

| May | Worker | Manager | Owner |
| --- | :---: | :---: | :---: |
| See the staff and the books | yes | yes | yes |
| Put goods into the company's vault and shops | yes | yes | yes |
| Take goods out of the vault | daily limit | yes | yes |
| Do staff-only jobs | yes | yes | yes |
| Set shop prices, take goods out of a shop | | yes | yes |
| Buy, place orders, set auto-trade rules, post jobs | | daily limit | yes |
| Sell from the company's vault | | yes | yes |
| Invite and dismiss workers | | yes | yes |
| Invite managers and founders, change roles, dismiss managers | | | yes |
| Set wages and limits, share profit, change name and logo | | | yes |
| Hand over or close the company | | | yes |

**Daily limits.** A worker may take 64 items a day out of the vault, and a manager may spend 1,000 credits a day. The
owner changes both on the Manage page. Goods a worker puts back count back. Leaving and joining again on the same day
does not start a new limit. Nobody can spend credits that are owed as wages.

**Invitations** last seven days, and a company can have 16 open. The invited player finds theirs in the Company tab and
decides for themselves; nobody is ever added without accepting. A company has at most 16 people, the owner included.

![The Staff page](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/company_staff.png)

## Acting for the company

Press **Act for the company** on the Info page. Until you press **Act for yourself** or close the hub, these tabs
work for the company:

- **Vault:** the company's goods. Moving items by hand needs a Bank Terminal, as with your own [Vault](Vault.md).
- **Market** and **My orders:** the company pays, and what it buys goes into its vault. It sells out of its vault, never
  out of your inventory. Merchant Houses trade with players only, not with companies.
- **Jobs:** you post jobs the company pays for.
- **Shop:** the company's shops.

Wallet, Invest, Trade and Auctions always stay your own. If you lose your place in the company while you act for it, the
hub goes back to you.

![The Info page](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/company_overview.png)

![The company's vault](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/company_vault.png)

## Wages

The owner sets a daily wage for each person on the Staff page, from 0 to 1,000 credits. Owners can have a wage too.

You earn your wage once a day, when you have been online for 30 minutes that day. It is paid straight into your balance.
Days are days of the server's economy clock.

**If the company cannot pay,** it pays what it has and owes you the rest. Owed wages are paid first as soon as credits
come in, the oldest first. Until then the company cannot share profit, and nobody can spend the credits that are owed.
Wages you have earned stay yours when you leave or are dismissed.

## Profit and books

The **Books** page shows income, wages, costs and profit for each of the last 30 days. Profit is income minus wages and
costs. Older days are kept as one sum. Money the founders put in is not income, and what comes back from a cancelled
order lowers the costs again. Staff and shareholders can read the books. Once the
company is on the [share market](Company-Shares.md#what-shareholders-see), only its staff can.

![The Books page](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/company_books.png)

On the Manage page the owner can **share profit**: type an amount, and every share gets the same part of it. What does
not divide evenly stays in the company. The amount must be at least one credit a share.

Shares are yours to keep. If you leave the company or are dismissed, you still get your part of every profit share.

## Staff-only jobs

A company can post contracts, deliveries and bounties like a player. With **For: staff only** a job is shown only to
people who work for the company, and only they can claim it. The payout is held from the moment of posting and goes to
whoever does the job; in the books it counts as a cost. Goods handed in go to the company's vault. Somebody who leaves
the company can no longer finish a staff-only job.

![A staff-only job](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/company_jobs.png)

See [Contracts and delivery](Contracts-and-Delivery.md) and [Bounties and auctions](Bounties-and-Auctions.md) for how
jobs work.

## Company shops and Auto-Traders

Place a [Player Shop](Player-Shops.md) or an [Auto-Trader](Auto-Trading.md) yourself, then open it and press **Hand
over**. Pick the company and press again to confirm. You can do this when you are a manager or the owner.

- A **shop** keeps its stock and its price. From then on its sales go to the company's balance. All staff can open and
  stock it; managers and the owner also set the price and take goods out.
- An **Auto-Trader** keeps the items inside, but its rule ends, and the budget goes back to whoever paid it. A manager or
  the owner then sets a new rule, paid by the company.
- **Take back** gives the block to the owner of the company.
- Managers and the owner can break the block. A shop's stock then goes to the company's vault.

With a map mod, managers and the owner also see the company's shops in their own "My shops" layer.

![A company shop](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/company_shop.png)

## Earning with other mods

Some things in other Nero mods can pay a company you work for instead of you:

- a **Serving Counter** in a NeroAgriculture restaurant,
- a **ferry** in NeroShips,
- a **ride** in NeroCoasters, for its tickets and photos.

Open its screen and press the button that shows who gets the money until it shows the company. Only the owner of the counter,
ship or ride can do that, and only they see the company's name there. When they leave the company, or the company closes, the
money goes to them again.

![A ferry that pays a company](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/company_ferry.png)

## Quests and trophies

With NeroQuests, the Trader's Ledger has five quests about companies: found one, be paid a wage, get a share of the profit,
list a company and buy shares in one. With NeroTrophies each of them is also a trophy, and having all five earns Captain of
Industry.

## In the companion app

The NeroLink app shows the companies you work for and the shares you hold: balance, books, your wage, prices and your open
orders. It shows a company's logo and not its name, because names stay in the game.

## The share market

A company that has been open for 14 days and has sold enough to players from outside can sell new shares to everybody. Other
players then buy and sell them on the Invest tab, and big decisions need a vote of everybody with shares.
[Company shares](Company-Shares.md) explains all of it, for owners and for buyers.

## When the owner leaves or stays away

- **Handing over.** The owner picks somebody from the staff and presses **Hand over**. Nothing changes until that person
  accepts. The old owner then becomes a manager. An owner cannot simply leave: hand the company over or close it.
- **A vote.** When the owner has not been online for 30 days, a manager or a shareholder can propose somebody from the
  staff as the new owner. The vote runs for three days, and every share is one vote. With more yes than no, the company
  changes hands. If the owner comes online before the end, the vote is off.
- **Nobody in charge.** After 90 days without its owner, a company closes by itself.

## Closing a company

A company on the [share market](Company-Shares.md#votes) closes only after a vote of its shareholders.

When a company closes:

1. Its orders, rules and jobs end, and what was held for them comes back to it.
2. Owed wages are paid, as far as the money reaches.
3. The rest of the balance is split by shares. The last few credits that cannot be split go to the person with the most
   shares.
4. Its goods, shops and Auto-Traders go to the person with the most shares. Between equals the owner comes first.

If nobody is left to take them, the credits go to the Reserve and the goods are destroyed.

## Settings

All of them are in `config/neroeconomy.properties` and are decided by the server.

| Key | Default | Meaning |
| --- | ---: | --- |
| `companiesEnabled` | true | Companies as a whole. Turned off, they stand still: nothing is paid, nothing is lost. |
| `companyFoundingFee` | 1,000 | The fee for founding. |
| `companyMinCapital` | 2,000 | The least the first founder puts in. |
| `companiesPerOwner` | 1 | How many companies one player may own. |
| `companiesPerWorker` | 3 | How many companies one player may work for, their own included. |
| `companyMaxStaff` | 16 | The most people in a company, the owner included. |
| `companyWageCap` | 1,000 | The highest daily wage. For a company on the share market, also the most it pays one person a day. |
| `companyBlockedWords` | empty | Words a company name may not contain, with commas between them. |

The settings for the share market are on the page about [company shares](Company-Shares.md#settings-for-server-owners).
[Configuration and administration](Configuration-and-Administration.md) lists the bounds of all of them.

## Commands for operators

These need permission level 3.

| Command | What it does |
| --- | --- |
| `/eco company list` | Lists companies with their ids, the first 20. |
| `/eco company rename <id> <name>` | Gives a company another name. |
| `/eco company close <id>` | Closes a company, as described above. |

On the server console the list shows ids only, so that names do not end up in the log.

## Privacy

People in a company see each other's names, roles, wages and shares. In a company on the share market this is only for
people who work there. Everybody else sees the company's name on its shops,
and nothing about who is in it, also when the company is on the share market. The store keeps no note of who bought, sold or took what for the company. See
[Privacy](Privacy-and-Erasure.md).
