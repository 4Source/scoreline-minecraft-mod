# Defining stats

Each stat your mod adds is one `StatDefinition`. You create it in your [provider](getting-started.md#3-write-the-provider), in two parts: `general(…)` or `about(…)` takes what every stat needs, and methods such as `format(…)` add what is optional. `build()` finishes it.

```java
StatDefinition.general("mymod", "balance", StatKind.GAUGE,
        player -> Bank.cents(player))
        .format(StatFormat.decimals(2).unit("coins")) // optional
        .icon(Items.GOLD_INGOT) // optional
        .build()
```

The TAB list then has a column *Balance* with values such as `37.50 coins`. `Bank` stands for your mod's own class here, as `Shop` and `Guilds` do below.

| Part | Says | Without it |
| --- | --- | --- |
| `general(…)` or `about(…)` | [What the stat is about](#general-stat-or-stat-about-something) | Needed |
| `"mymod", "balance"` | [The ID](#the-id-and-the-name), which also gives the name's translation key | Needed |
| `StatKind` | [Whether the value only rises](#counter-or-gauge) | Needed |
| The function | [A player's value](#the-value) | Needed |
| `format(…)` | [How the value is written](#the-format) | A whole number |
| `type(…)` | [What several general stats have in common](#a-type-for-general-stats) | No type |
| `icon(…)` | [The item beside the name](#the-icon) | No icon; a stat about an item or block shows that one |

## General stat or stat about something

A **general stat** has one value per player and a name of its own:

```java
StatDefinition.general("mymod", "quests_completed", StatKind.COUNTER,
        player -> Quests.completed(player)).build()
```

A **stat about something** has a value per player for each item, block or mob it is about. `StatAbout` says which, and the function also gets the one it is asked for:

```java
StatDefinition.about(StatAbout.everyItem(),
        "mymod", "times_sold", StatKind.COUNTER,
        (player, item) -> Shop.timesSold(player, item)).build()
```

This one definition gives the player a stat for every item, such as *Bread: Times Sold*, and each can be a column. The stat picker lists it below the item. You name only what is counted, "Times Sold"; the item's name comes from Minecraft.

| | One | Those in a tag | Every one |
| --- | --- | --- | --- |
| Item | `StatAbout.item(Items.BREAD)` | `StatAbout.items(ItemTags.PICKAXES)` | `StatAbout.everyItem()` |
| Block | `StatAbout.block(Blocks.BEACON)` | `StatAbout.blocks(BlockTags.LOGS)` | `StatAbout.everyBlock()` |
| Mob | `StatAbout.mob(EntityTypes.ZOMBIE)` | `StatAbout.mobs(EntityTypeTags.UNDEAD)` | `StatAbout.everyMob()` |

The function gets an `Item`, a `Block` or an `EntityType<?>`. None of these stats is a total: for "Pickaxes Repaired" over all pickaxes, make a general stat that adds them up.

### A list of your own

For items, blocks or mobs that you choose, use a tag if you can. Make one definition per object only when your mod learns the list at the server's start, such as from its config.

| | A tag (preferred) | One definition per object |
| --- | --- | --- |
| The list comes from | A file in your mod | Your code, when the server starts |
| Changing it | A data pack can, also while the server runs with `/reload` | Only your mod can, with a restart of the server |
| Counts towards the [limit](#limits) of 1,000 definitions | Once, however long the list is | Once per object |

#### With a tag

Write the list into your mod as `data/mymod/tags/item/for_sale.json`. For blocks and mobs, the folder is `block` or `entity_type` in place of `item`.

```json
{
    "values": ["minecraft:bread", "minecraft:diamond_pickaxe"]
}
```

One definition then covers them all:

```java
StatDefinition.about(
        StatAbout.items(TagKey.create(Registries.ITEM,
                Identifier.fromNamespaceAndPath("mymod", "for_sale"))),
        "mymod", "times_sold", StatKind.COUNTER,
        (player, item) -> Shop.timesSold(player, item)).build()
```

#### With one definition per object

Give all of them the same ID, so players see one kind of stat, "Times Sold":

```java
List<StatDefinition> stats = new ArrayList<>();
for (Item item : Shop.itemsForSale()) {
    stats.add(StatDefinition.about(StatAbout.item(item),
            "mymod", "times_sold", StatKind.COUNTER,
            (player, sold) -> Shop.timesSold(player, sold)).build());
}
return stats;
```

Leave out unknown items: for an ID that does not exist, Minecraft's registry gives air, and `StatAbout.item` throws an exception for it.

## The ID and the name

The first two texts make the ID: `"mymod"` and `"balance"` give `mymod:balance`. The first must be your mod's ID, as Scoreline uses it to find your language files and to name your mod in the stat picker. Do not change an ID once players use it: their columns name the stat by it.

Scoreline also builds the translation key from the ID:

| Definition | Key | Text in `en_us.json` |
| --- | --- | --- |
| `general("mymod", "balance", …)` | `stat.mymod.balance` | The stat's name: `Balance` |
| `about(…, "mymod", "times_sold", …)` | `stat_type.mymod.times_sold` | What it counts: `Times Sold` |

The texts belong in `assets/<mod ID>/lang/<language>.json`, also when the mod is only on the server. The server sends each player the text in their language, else the English one, so always have an `en_us.json`. A player's game that has a text of its own for the key uses that, so a resource pack can change it.

To use another key, pass the ID as an `Identifier`, followed by the whole key. Minecraft's own keys work too and need no text of yours:

```java
StatDefinition.general(Identifier.fromNamespaceAndPath("mymod", "level"),
        "mymod.gui.level", StatKind.GAUGE,
        player -> player.experienceLevel).build()
```

## Counter or gauge

- `StatKind.COUNTER`: a value that only rises, such as completed quests.
- `StatKind.GAUGE`: a value that goes up and down, such as a balance.

The TAB list shows both the same way. The history graphs of a later version need the difference: they show how much a counter grew, and what a gauge stood at.

## The value

The function gets the player, who is always online, and returns a whole number (`long`). For parts of a whole, such as cents or seconds, see [the format](#the-format).

It runs on the server thread for every request, so it must answer at once: keep the values in memory, and never read a file or a database in it.

Return `NO_VALUE` for a player who has none. The list then shows "–", which says something else than 0:

```java
StatDefinition.general("mymod", "balance", StatKind.GAUGE,
        player -> Bank.hasAccount(player)
                ? Bank.cents(player) : StatDefinition.NO_VALUE).build()
```

## The format

`format(…)` says what the number counts and so how it is written:

| Format | The value counts | 1234 is written as |
| --- | --- | --- |
| `StatFormat.number()` | Whole numbers | `1,234` |
| `StatFormat.decimals(2)` | The smallest decimal place, with 1 to 9 places | `12.34` |
| `StatFormat.time()` | Game ticks, 20 in a second | `00 h 01 m 01 s`, or in the [time format](../players/configuration.md#timeFormat) the player chose |
| `StatFormat.distance()` | Centimetres | `12.34 m` |

If your mod counts in another measure, convert in the function. For a time in seconds:

```java
StatDefinition.general("mymod", "time_on_quests", StatKind.COUNTER,
        player -> Quests.seconds(player) * 20)
        .format(StatFormat.time()).build()
```

### Units

Numbers and decimals may have a unit: `StatFormat.decimals(2).unit("coins")`. The unit is a text in your language files under the key `unit.<mod ID>.coins`, with `%s` where the number stands:

```json
{
    "unit.mymod.coins": "%s coins",
    "unit.mymod.currency": "$%s"
}
```

So each translation decides on which side the unit stands and whether there is a space. The text needs exactly one `%s`; a percent sign is written `%%`, as in `%s%%`. Without a text that fits these rules, the list shows the number alone.

Use `unitKey(…)` for a whole key of your choice. Times and distances write their own units: a unit on them throws an `IllegalStateException`.

## A type for general stats

The names of stats about something have two parts: *Bread: Times Sold* says which item, then what is counted. The second part is the **type**. A general stat has only a name, such as *Balance*, and most need no more.

Give general stats a type when your mod measures **the same for several things that are no items, blocks or mobs**, such as the reputation with each guild:

```java
StatDefinition.general("mymod", "reputation_wizards", StatKind.GAUGE,
        player -> Guilds.reputation(player, "wizards"))
        .type("reputation").build(),
StatDefinition.general("mymod", "reputation_knights", StatKind.GAUGE,
        player -> Guilds.reputation(player, "knights"))
        .type("reputation").build()
```

```json
{
    "stat.mymod.reputation_wizards": "Wizards",
    "stat.mymod.reputation_knights": "Knights",
    "stat_type.mymod.reputation": "Reputation"
}
```

Players then see *Wizards: Reputation* and *Knights: Reputation*. You could also write that whole text as the name, but a type has two advantages:

- "Reputation" is translated once, not once per guild.
- The [header style](../features/tab-list.md#column-headers) the player chose applies. With *Icon and type*, a stat that has an [icon](#the-icon) shows only the icon and *Reputation*, which keeps the column narrow. So give each of these stats a different icon.

The type changes only how the name is written. Each stat keeps its own ID and value, and the stat picker does not group them.

Use `typeKey(…)` for a whole key of your choice. A stat about something already has a type, so `type(…)` on it throws an `IllegalStateException`.

## The icon

`icon(…)` takes an item, or a block that has one. The stat picker shows it, and the column header too in the [header styles](../features/tab-list.md#column-headers) with an icon. General stats and those about mobs may have one. A stat about an item or block shows that one, and `icon(…)` on it throws an `IllegalStateException`.

## Limits

| What | Limit |
| --- | --- |
| ID of a stat, with its namespace and colon | 64 characters |
| ID of the item, block, mob or tag it is about, and of its icon | 64 characters |
| Translation key | 64 characters, printable ASCII without spaces |
| Text of a name or type | 80 bytes in UTF-8; a longer one is cut and ends in "…" |
| Text of a unit | 16 bytes in UTF-8 with its `%s`; a longer one is not used |
| Definitions on a server, of all mods together | 1,000 |

The keys Scoreline builds from an ID are longer than the ID. With them, the ID of a general stat can have 59 characters and that of a stat about something 54; for a longer one, pass [a key of your own](#the-id-and-the-name).

A definition that breaks a limit for IDs or keys throws an exception when it is made, and so does one about air or with an icon that is no item. It then costs your mod all its stats, as the provider [fails as a whole](concepts.md#when-something-goes-wrong).

## A complete mod

[Example Mod](https://github.com/4Source/scoreline-minecraft-mod/tree/master/example-mod) has a stat for each way shown here, and Scoreline is tested with it. Its stats are all in [`ExampleStats.java`](https://github.com/4Source/scoreline-minecraft-mod/blob/master/example-mod/src/main/java/com/example/examplemod/ExampleStats.java).
