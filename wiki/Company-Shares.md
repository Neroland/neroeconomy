# Company shares

A [company of players](Player-Companies.md) that does well can go on the **share market**. It then sells new shares to
other players, and anybody can buy a part of it. The company gets credits to grow with. The buyers get a part of every
profit it shares, and a say in its big decisions.

This is not the same as the made-up companies on the [exchange](Exchange-and-Investing.md). There you always buy from the
server. Here you buy from the company or from another player, and it can go well or badly.

**Put in only what you can miss.** The Reserve does not protect this money. A company can lose its credits, and a share
can only be sold when somebody wants to buy it.

**The owner decides what the company buys and what happens to its goods. Only invest in people you trust.**

## When a company is ready

The **Shares** page of the Company tab shows how far a company has come. It needs all three of these:

- It has been open for **14 days**.
- It has sold goods for **10,000 credits**.
- It has had **5 different customers**.

Only sales to players who do not work for the company and hold none of its shares count, so a company cannot buy its way in
with its own staff. What guests pay a company in other Nero mods, such as for a meal or a ferry ticket, counts too.

![The Shares page before the company is ready](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/company_shares_not_listed.png)

## Going on the share market

Only the owner can do this. On the Shares page, type how many new shares to sell and the price of one, then press **Sell
shares** twice. Before the second press the page tells you how big your own part will be afterwards, and how many credits
come in if all of them sell.

![The last check before the company goes on the share market](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/company_shares_confirm.png)

- You can offer as many new shares as there are already, but not more. A new company has 1,000.
- The price you pick is the first price of a share.
- The credits for new shares go to the company, not to you.
- If the company was still taking in founders, that ends now.
- The company's open buying orders and buying rules end, and their credits go back to it. Jobs with a reward the company may
  [no longer pay](#what-the-company-may-still-spend) end too. Post them again within the limits.
- There is no way back. A company leaves the share market only by closing.

### What happens to your part

New shares make everybody's part smaller, because the company is then cut into more pieces. The number of shares you hold
stays the same.

Say Ada holds 800 of the 1,000 shares of her bakery and Ben holds 200. Ada sells 250 new shares at 20 credits each, and
all of them are bought.

| | Before | After |
| --- | ---: | ---: |
| Shares in all | 1,000 | 1,250 |
| Ada's 800 shares | 80 % | 64 % |
| Ben's 200 shares | 20 % | 16 % |
| New shareholders | none | 20 % |
| Credits the company got | | 5,000 |

If the bakery then shares out 2,500 credits, every share gets 2. Ada gets 1,600, and she would have got 2,000 before. It
was worth it if the 5,000 credits help the bakery to earn more than it did.

## Buying and selling shares

Open the **Invest** tab at an Exchange Terminal or with `/eco hub invest`, and press **Player firms**. The list shows every
company on the share market. Pick one and press **Open**.

![The list of player companies](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/invest_player_companies.png)

You see the last price, today's lowest and highest price, and what people offer and want. **Worth today** is what one share
would get if the company closed now: its free credits, split over all the shares. Goods, shops and good ideas are not in
that number.

Type how many shares you want and the price for one. Press **Buy** or **Sell**, read the line that says what will happen, and
press again.

![Buying shares of a player company](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/invest_company_trade.png)

- **The best price goes first.** Between equal prices, the older order does.
- **You never pay more than you typed.** If somebody already sells for less, you pay their price and the rest of your
  credits comes back.
- **Buying sets credits aside** until the order is filled, cancelled or over. Starting credits that are still locked cannot
  be used.
- **Shares you offer stay yours** until somebody buys them. They keep their part of the profit and their vote.
- **An order lasts 7 days.** What was not traded by then comes back. You can cancel sooner: pick the order and press
  **Cancel**.
- You can have 5 open orders in one company. There is no fee.

### Why your share does not sell

- **Nobody wants it at that price.** Look at the list of buyers. To sell at once, ask for no more than the best of them
  offers.
- **The price is outside today's limits.** The order is marked as waiting, and is looked at again when the limits reach it.
- **The company buys back above what a share is worth.** Such an order waits as well.
- **Somebody else was first.** Cheaper offers, and older ones at the same price, go before yours.
- **The company still sells new shares.** As long as it does, buyers can take those instead.
- **You are a founder.** Founders can sell 7 days after the company went on the share market.
- **The share market stands still,** because the server has switched it off or closed the market. Nothing is lost, and you
  can still cancel.

If nobody buys at all, you keep the share and its part of the profit.

## Daily limits

A share can move by at most 20 % a day, up or down, counted from the last price of the day before. With a last price of 50
credits, orders from 40 to 60 are taken the next day. A cheap share can always move by at least 1 credit. Days are days of
the server's economy clock.

## Votes

On the share market, the owner no longer decides everything alone. Three things need a vote:

- selling more new shares,
- a new owner,
- closing the company.

A vote runs for **3 days**. Every share is one vote, and yes needs more than half of the votes that were cast. The shares count
as you hold them when the vote ends, and you can change your mind until then. Only one vote runs at a time.

People who work for the company vote on its **Shares** page. Everybody else votes on the page of the company in the Invest
tab. Nobody sees who voted for what.

If fewer new shares are allowed when the vote ends than were asked for, the company offers as many as it may. A company
with no shares left, because every holder was erased, has nobody to ask: its owner can close it at once.

![The Shares page with a vote running](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/company_shares.png)

![A vote on the page of a company](https://raw.githubusercontent.com/Neroland/neroeconomy/main/wiki/images/invest_company_vote.png)

The owner can ask for a new owner at any time. Managers and shareholders can do so when the owner has been away for 30 days,
as in [any other company](Player-Companies.md#when-the-owner-leaves-or-stays-away). Everything else, such as wages, prices
and sharing profit, stays with the owner.

## Your part of the profit

When the owner shares profit on the Manage page, every share gets the same number of credits, straight into your balance. It
does not matter whether you are online or how long you have had the share. Nobody has to share profit: read the page of the
company, and talk to its owner, before you buy.

## Buying shares back

The owner can have the company buy its own shares. Type a number and a price on the Shares page and press **Buy back** twice. The
company pays with its own credits, but never with credits it owes as wages.

A company pays at most what a share is **worth today**, rounded up to a whole credit, so nobody gets more out of it than
their part. The page shows the highest price. If a share is worth less than today's lowest price, no buying back is possible
that day, and the page says so. An order waits while its price is above what a share is worth, and a buy-back never moves the
price of a share. The owner can always cancel the company's orders, also while the server has switched companies off.

Shares it gets back cease to exist, so everybody who keeps theirs then holds a bigger part. A company cannot buy back while it
is still selling new shares, and at least one share always remains.

## What the company may still spend

Shareholders' credits belong in the business, so a company on the share market has limits:

- It pays at most **one and a half times the market price** for goods.
- For goods without a market price, and for renamed, enchanted or damaged ones, it spends at most **1,000 credits a day** in
  all.
- **Goods handed in for a job count as bought,** with the same two limits. The reward is the price.
- It pays **one person at most 1,000 credits a day**, wages and payouts for bounties together. This counts for everybody,
  whether they work there or not.

A job with a reward that can never be paid is refused when it is posted. If only today's limit is used up, hand the goods in
tomorrow; you keep them until then.

The limits on goods hold for everybody who buys for the company, and for its Auto-Traders too. The 1,000 credits are the server's highest daily
wage (`companyWageCap`).

The limits do not say what the company buys. The owner picks the goods, and can take them out of the company's vault.

## What shareholders see

Everybody can see the prices, how many shares there are and what one is worth. If you hold shares but do not work for the
company, you also see your own shares, your orders and the running vote. The balance, the books, the staff and the wages are
for the people who work there.

## When the company closes

After a yes to closing, all open orders for shares end first and the credits behind them go back. Then the company closes like
any other: wages it owes are paid, and the rest of its credits is split by shares. Its goods, shops and Auto-Traders go to the
person with the most shares. See [Closing a company](Player-Companies.md#closing-a-company).

Two things need no vote: a company closes by itself when its owner has been away for 90 days, and an operator can close one.

## Fair play

- **No pushing prices with a friend.** Only the first 20 shares that the same two players trade with each other in a day can
  move the price. You cannot trade with yourself.
- **No quiet takeover.** Nobody but a founder can buy more than a quarter of the shares, open orders included.
- **No quick exit.** Founders wait 7 days before they can sell.
- **No emptying the company.** The limits above stop an owner from paying the shareholders' credits out to friends. They do not
  stop an owner from buying goods and using them up, so look at who runs the company.
- **No made-up customers.** Staff and shareholders do not count as customers.

None of this says that a company is well run. [Fair play](Fair-Play.md) has the rules for the whole economy.

## Settings for server owners

All of them are in `config/neroeconomy.properties` and are decided by the server.

| Key | Default | Bounds | Meaning |
| --- | ---: | --- | --- |
| `companyListing` | true | true or false | Let companies go on the share market. Off, there are no new listings, orders, trades or votes. Open orders wait, and can be cancelled. |
| `companyListingDays` | 14 | 0 to 365 | Days a company has to be open first. |
| `companyListingSales` | 10,000 | 0 to 1,000,000,000 | Credits it has to have sold for, to players from outside. |
| `companyListingCustomers` | 5 | 0 to 100 | Different customers from outside it has to have had. |
| `companyDailyPriceLimit` | 20 | 1 to 100 | How far a share can move in a day, in percent. |

`companyWageCap` also sets the daily limits in [What the company may still spend](#what-the-company-may-still-spend).

## Privacy

- Nobody sees who wants to buy or sell, who holds which shares or who voted for what. The exception is the company itself: its
  people see each other's shares on the Staff page.
- Until a company has had enough customers, the server remembers their ids to count each one once. After that the ids are
  deleted.
- Your shares and open orders are in your [data export](Privacy-and-Erasure.md#export). When you are erased, your orders end
  and your shares cease to exist.
- Shares of player companies are not in the companion app and not on any map.
