This module builds the e4all Legacy coremod for MinecraftForge 1.4.7. Place the built jar in the Forge `coremods` folder. The coremod bundles Mixin 0.7.11 (shaded) and uses its ASM library to patch `IntegratedServer` and Netty's `NativeLibraryLoader`; it does not bootstrap Mixin.

Tested in a Prism Launcher Forge 1.4.7 client (3.2.2-beta): the coremod loaded, the LAN world started, chat showed the join address, and a Bore tunnel was created to a local Bore server. No guest joined.
