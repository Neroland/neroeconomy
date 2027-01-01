# Demo exhibit images

Screenshots of the NeroEconomy exhibit in Neroland Core's Nero Mods Demo world (**Singleplayer → Nero Mods Demo**), used by
the wiki.

```
./gradlew :fabric:26.4.1:captureDemo
```

A **local**, opt-in task: it opens a Minecraft window, picks the demo world from the menu, creates it, and saves one
1920x1080 screenshot per stop to `fabric/versions/26.4.1/build/demo-capture/`. Copy the ones to keep here as
`neroeconomy_demo_<slug>.png`. No other task depends on it, its code is in the Fabric 26.4.1 test source set (not in the
released jar), and crash reporting is off for the run.

The shots are data, in `fabric/src/gametest/resources/demo_shots.json`: `camera` and `target` are positions inside the plot,
counted from its north-west corner, `open` right-clicks a block first, and `commands` run before the frame. The images
contain no player names, chat or other player data.

The pictures of the Company and Invest screens in `wiki/images/` come from a second local task,
`./gradlew :fabric:26.4.1:captureCompanies`. It makes a world with three made-up companies, walks through the pages and saves
them to `fabric/versions/26.4.1/build/company-capture/`.
