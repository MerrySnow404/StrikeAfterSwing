# Publishing

Each target applies `gradle/target-conventions/publish.gradle`. The shared script publishes the target's Java component to the Sighs Maven repository and derives its Maven coordinates from that target:

```text
groupId:    mod_group_id
artifactId: <mod_name>-<target directory>
version:    mod_version
```

A version containing `SNAPSHOT` is sent to `maven-snapshots`; every other version is sent to `maven-releases`. Set credentials only in the publishing shell or CI secret store:

```powershell
$env:SIGHS_PUBLISH_USER = '<username>'
$env:SIGHS_PUBLISH_PASSWORD = '<password>'
```

Build or publish one target from its own directory with the JDK declared in its `ci.properties`:

```powershell
cd targets\fabric-1.20.1
.\gradlew.bat publish
```

The generated POM intentionally omits the target build classpath. Minecraft, loader, mappings, and `common` are packaged or supplied by the runtime rather than exposed as Maven dependencies.

`targets/forge-1.16.5` keeps its legacy ForgeGradle 4.1 build and does not apply this script, so it is not part of the per-target `publishMods`/`publish` flow. Build and publish the other eight enabled targets from their own directories with the JDK declared in each `ci.properties`.

The shared convention script also injects the common resources through the relative path `../../common/src/main/resources`, so every published jar carries the shared assets. For the published artifact it prefers `remapJar` first, then `reobfJar`, and falls back to `jar`.
