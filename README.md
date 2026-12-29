# Quill Rivers (Minecraft Java 26.3, Fabric)

Untested: this code has not been compiled or played yet. Try it on a copy of your world.

## Get the .jar using GitHub (nothing to install)
1. Make a free account at github.com and create a new repository.
2. Upload everything in this folder, including the hidden `.github` folder.
   If it doesn't upload, use Add file > Create new file, name it
   `.github/workflows/build.yml` and paste in that file's contents.
3. Open the Actions tab and wait for "Build mod" to finish.
4. Open the run and download `quillrivers-jar`. Unzip it.

Or on your PC with JDK 25 and Gradle 9.9.2: run `gradle build`; the jar is in `build/libs`.

## Install
Fabric Loader 0.20.1 for 26.3, then put Fabric API and the jar in your `mods` folder.
On a server only the server needs this mod.

## Play (creative mode + cheats or operator)
- `/quill` gives the River Quill (a named stick)
- Right-click: add a point. Draw rivers from high ground to low.
- Left-click a block: remove the last point
- Sneak + right-click a block: menu (river/lake, looks, width, depth, build, undo)
- Lake: 1 point for a round one, 3 or more to draw its outline

Undo history is lost when the world closes.
