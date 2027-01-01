<p align="center">
<img src="https://static.bg-software.com/imgs/wildstacker-logo.png" />
<h2 align="center">The first ever multi-threaded stacking solution!</h2>
</p>

This is a fork of [WildStacker](https://github.com/BG-Software-LLC/WildStacker), reduced to what one server needs:

- one Minecraft version, **26.4** on Paper and its forks, instead of every one since 1.8;
- items, entities, spawners and barrels; stacked buckets and stews are gone;
- links with SuperiorSkyblock2, Vault, WorldGuard, FastAsyncWorldEdit and PlaceholderAPI only;
- a menu to take blocks out of a barrel (`barrel-menu.yml` and `barrel-menu-messages.yml`), first written by Topicfly
  for SkyHand.

The database, the items of the players and the API are those of the original plugin.

## Compiling

Java 25 is the only thing needed. `./gradlew build` compiles the plugin, runs the tests and writes both jars to `target/`:
`WildStacker-<version>.jar` for the server and `WildStacker-API.jar` to compile other plugins against.

## Following a new version

The plugin does not enable on a Minecraft version it was not built for: everything that calls the internals of the
server is in the `nms` package, written for that one version.

1. Change `minecraftVersion` in `build.gradle`, it is the only place.
2. Run `./gradlew build`. What does not compile is what the server changed.
3. When a fix is not obvious, compare the two last modules of the original plugin: `git fetch upstream`, then
   `git diff --no-index NMS/v26_4 NMS/<next>` in a checkout of `upstream/dev`.

## API

The API is in the `com.bgsoftware.wildstacker.api` package, unchanged. The
[API of the original plugin](https://github.com/BG-Software-LLC/WildStacker#api) works with this fork.

## License

This plugin is licensed under GNU GPL v3.0

This plugin uses HikariCP which you can find [here](https://github.com/brettwooldridge/HikariCP).
