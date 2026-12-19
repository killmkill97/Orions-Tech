# Development dependencies

Download the **Minecraft 1.21.1 NeoForge** builds of these mods and place the JARs in this directory. Gradle looks for the exact filenames below. Git ignores the JARs.

| Filename | Compile | Run the development client |
| --- | :---: | :---: |
| `gridengineering-1.4.4.1.jar` | Required | Required |
| [`fusion-1.3.16-neoforge-mc1.21.1.jar`](https://www.curseforge.com/minecraft/mc-mods/fusion-connected-textures/files/9070353) | Required | Required |
| [`emi-1.1.24+1.21.1+neoforge.jar`](https://modrinth.com/mod/emi/version/1.1.24%2B1.21.1%2Bneoforge) | Required | Required by the default configuration |
| `appliedenergistics2-19.2.20.jar` | Required | Required unless you pass `-PwithoutAe2` |
| `guideme-21.1.22.jar` | Optional | Required when running with AE2 |

To test without Applied Energistics 2, pass `-PwithoutAe2` to `runClient`. This skips AE2 and GuideME at runtime. Keep the AE2 JAR here for compilation.

Gradle resolves Jade and KubeJS from Maven repositories. Orion's Tech compiles Kmutliblock and Spaced Core directly from [the integrated sources](../neoforge-1.21.1/src/integrated/).

See [gradle.properties](../neoforge-1.21.1/gradle.properties) for version settings and [build.gradle](../neoforge-1.21.1/build.gradle) for the full dependency list. For a regular game installation, see [Playing the mod](../README.md#playing-the-mod).
