# Upgrading to 10.0.0

The plugin now requires **Java 21 or newer**.

# Upgrading to 9.0.0

The `checkIsolation` task and the FSM Dependency Detector integration have been removed
because the FSM Dependency Detector service has been discontinued. The following
`firstSpiritModule` extension properties no longer exist:

* `isolationDetectorUrl`
* `isolationDetectorUsername`
* `isolationDetectorPassword`
* `isolationDetectorWhitelist`
* `contentCreatorComponents`
* `complianceLevel`
* `maxBytecodeVersion`
* `firstSpiritVersion`

Build scripts that set any of these properties or invoke `checkIsolation` must remove
those settings. The `checkCompliance` task (ArchUnit-based, fully local) is unaffected
and continues to work as before.

# Upgrading to 8.0.0

* This version provides compatibility with the Gradle Configuration Cache. Since this
  [disallows the usage of certain types](https://docs.gradle.org/9.4.1/userguide/configuration_cache_requirements.html#config_cache:requirements:disallowed_types) after the configuration phase, it is no
  longer possible to reference custom project properties in annotations for project-apps or web-apps.
* The placeholder `$artifact` is no longer available in module descriptor templates.

# Upgrading to 7.0.3

* The deprecated module descriptor `module.xml` is no longer supported, please rename any existing template
  to `module-isolated.xml`. In case both files were present, it is sufficient to just delete `module.xml` because
  it will be ignored anyway.

# Upgrading to 7.0.1

* Resources for web-app components now use a consistent naming pattern which includes the project name.
* This version removes some lazy initialization. Please refrain from using `tasks.assembleFSM.get()` if possible.

# Upgrading to 7.0.0

* With version 7.0.0, the minimal required Gradle version has been raised to 8.11.

# Upgrading from 6.0.0 to 6.1.0

* Dependencies not defined using fs-configurations like `fsModuleCompile` will no longer be placed in the `lib`
directory. This results in smaller FSM files without any side effects since those files were not visible to the 
classloader anyway.
* If a project specifies multiple versions of the same library, this will now result in a build error pointing out that
only a single version is going to be included in the FSM. In case your build fails with an error message like below,
please check the dependency tree of your project to ensure consistent versions. 

```
* What went wrong:
Execution failed for task ':validateDescriptor'.
> File 'lib/commons-io-2.10.0.jar' specified for resource 'commons-io:commons-io' in component of
  type 'web-app' with name 'custom-webapp' but is not found in the FSM. However, the different
  version 'lib/commons-io-2.7.jar' was found. Please check your project for inconsistent dependency versions.
```

# Upgrading from 5.x.x to 6.0.0

* When packaging an FSM file, only `fsm-resources` of the current project and its dependencies will be included.
Previously, all subprojects of the root project had been evaluated in this step. Please verify the contents of
your module after upgrading.

# Upgrading from 4.x.x to 4.5.0

* The FSM task will no longer be added to the default publications automatically. In order to publish the FSM,
add a configuration block like

```kotlin
publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            artifact(tasks.assembleFSM)
            artifactId = "my-module-name"
        }
    }
}
```

# Upgrading from 4.0.0 to 4.1.0

* Resources defined with the `@Resource` annotation now use
`com.espirit.moddev.components.annotations.params.resource.Scope` instead of
`de.espirit.firstspirit.server.module.ModuleInfo.Scope`.
* The `@WebResource` annotation no longer defines a scope because it is not necessary.

# Upgrading from 3.x.x to 4.0.0

With version 4.0.0, support for legacy modules has been dropped. Additionally, some
deprecated features were removed.

## Support for legacy modules dropped

Since the "legacy mode" of FirstSpirit has been dropped with 2022-03 and the "isolation mode" being the
default for new installations for some time now, legacy modules can no longer be created with this
plug-in. For most users creating "hybrid" modules until now, a few changes need to be made during
the upgrade:

* When using a custom template for the module descriptor, it has to be named `module-isolated.xml`. If
  there is also a `module.xml`, this has to be deleted.
* The `resourceMode` of the `firstSpiritModule` extension is no longer available.
* Annotating a class with `@Resource` or `@WebResource` does not support the `mode` attribute anymore.
* When specifying a dependency with a configuration like `fsModuleCompile`, the `skipInLegacy` attribute
is no longer evaluated.

## New version of the annotations dependency: 2.0.0

The annotations dependency is added automatically added but may also be defined in subprojects. Please
ensure using at least version 2.0.0. 

## Removed deprecated configurations

Since version 3.0.2, the configurations `fsProvidedCompile` and `fsProvidedRuntime` were marked as deprecated
and are now removed entirely. When upgrading older modules, replace both of them with `compileOnly`.

## GadgetComponent

In FirstSpirit 2021-08 the `GadgetComponent` API has changed. After upgrading this plugin to 4.0.0 or later, only
the new version of the API will be supported. If you still need support for detecting older GadgetComponents,
you have to stick with version 3.x.x of this plug-in until your FirstSpirit libraries can be upgraded.

## Minimum JDK version: 11

Building modules with JDK 8 is no longer supported, the new minimum version is 11.