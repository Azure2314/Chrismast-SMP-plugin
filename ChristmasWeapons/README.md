# ChristmasWeapons 1.2.0 (source project)

Target: Paper 1.21.11, Java 21.

## Build the plugin JAR

This is a Gradle Java project. With Java 21 and Gradle 8+ installed, run from this folder:

```bash
gradle build
```

The compiled plugin will be created at `build/libs/ChristmasWeapons-1.2.0.jar`.

The Paper API dependency must be downloaded from Paper's Maven repository during the build, so the first build needs internet access.

## Install

1. Stop the Paper server.
2. Upload the compiled JAR into the server's `plugins/` folder.
3. Upload and enable the separate `ChristmasWeapons-Texture-Pack.zip` resource pack.
4. Start the server.

## Commands

- `/xw list`
- `/xw give <player> <weapon-id>` (admin permission)
- `/xw reload` (admin permission)
- `/editrecipe <weapon-id>` (OP only): opens a 3x3 ingredient editor. Put one ingredient in each grid slot, then click the emerald block to save. The recipe is saved in `plugins/ChristmasWeapons/config.yml` and registered as a shapeless crafting recipe.

Weapon IDs: `frostmourne`, `emberfang`, `hollybreaker`, `starfall`, `glacier_wrath`, `noels_judgment`, `silent_night`, `evergreen`.

## Resource pack model data

The plugin assigns CustomModelData 101-108 to the eight weapon items. The separate texture pack maps those values to the custom weapon sprites.

## Notes

This source archive adds the OP-only `/editrecipe` GUI and CustomModelData values for the texture pack. It is source code, not a compiled JAR. The `/wielders` registry and 20-minute one-of-each ritual system discussed separately are not implemented in this archive yet.
