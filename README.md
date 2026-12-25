# NeoMatica Server

[NeoMatica](https://github.com/Velsnegar/NeoMatica) with a Printing Station: blocks and items that build schematics in survival
mode. **It has to be on the server and on every client.** To play on servers that do not have it, use NeoMatica itself, which
adds no blocks or items. Install only one of the two.

An unofficial port of [Schematica](https://github.com/Lunatrius/Schematica) by Lunatrius to NeoForge for Minecraft 1.21.1.

Reads `.nbt` (structure blocks, Create), `.schematic` (Minecraft 1.12 and older), `.litematic` (Litematica) and
`.schem` (WorldEdit, Sponge) files, and saves `.nbt`.

Everything is in one window with a tab for each task. Drag the window by the bar with the schematic name, pull at its edges or
corners to resize it, and double-click the bar to restore it. In creative mode in single player, the Print tab builds everything
at once. The Swap tab exchanges one kind of block for another, including blocks of mods you do not have.

## Printing Station

In survival mode and on servers, a Printing Station builds the hologram by itself, like a 3D printer, even when you are away.

- Join it with print cables to the chests with the materials. The Chests tab shows them.
- It burns fuel for each block: first its own, then that of furnaces on its cables. A hot blaze burner of Create works as well.
  As long as the player who started the print is in creative mode, it needs no fuel, but always the materials.
- With Create installed, a Rotation Hitch replaces the fuel. Put its back against the station or a cable, and a shaft at its
  front. It needs medium speed (30 RPM by default), and more force with each upgrade: from 4 to 24 stress units for each RPM.
  When it stops or the network is overstressed, the station burns fuel again.
- Blocks with water in them cost a bucket of water, unless there is water in that place already. The empty bucket comes back.
- When something is in the way or missing, it waits: green means printing, yellow that it needs something, red that a cable or
  chest is missing or that two stations share cables. It can also leave out everything that is missing.
- It only breaks blocks if you choose one of the modes that replace them. They are
  erased, with what is in them, and drop nothing.
- The list beside its menu shows what is still missing.
- Five upgrades, each made from the one before, raise the speed from 2 to 64 blocks per second, and the fuel for each block
  up to three times.
- A button changes the station, its cables and the frame between the industrial and the futuristic look.

The Printing Wrench selects areas and moves the schematic. Sneak and right-click with it, or with a wrench of another mod, to
take off a station, a cable or a hitch.

See `NOTICE.md` for credits and licenses.

## Building

Requires JDK 21. Run `gradlew build`; the jar is written to `build/libs`.

On Windows, if Gradle fails with `Unable to establish loopback connection`, point Java's
Unix socket directory at another existing folder before running it:

    $env:JAVA_TOOL_OPTIONS = "-Djdk.net.unixdomain.tmpdir=$env:USERPROFILE\.gradle\uds"

## Status

- [x] Stage 0: project, configuration, key bindings
- [x] Stage 1: load schematics (`.nbt`, and `.schematic` from 1.12 and older)
- [x] Stage 2: render the preview
- [x] Stage 3: save schematics
- [x] Stage 4: printing station
- [ ] Stage 5: materials (done), flip/rotate (done), replace (done), server downloads
