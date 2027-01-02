This module builds the e4all Legacy coremod for MinecraftForge 1.5.2. Place the built jar in the Forge `coremods` folder. The coremod bundles Mixin 0.7.11 and log4j 2.3.2 (shaded) and uses the bundled ASM library to patch `MinecraftServer` and Netty's `NativeLibraryLoader`; it does not bootstrap Mixin.

Tested in a Prism Launcher Forge 1.5.2 client (3.2.2-beta): the coremod loaded, the LAN world started, chat showed the join address, a Bore tunnel was created to a local Bore server, and a TCP connection to the tunnel port succeeded. No guest joined.
