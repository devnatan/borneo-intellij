# Borneo for IntelliJ IDEA

First-class [Borneo](https://github.com/saiintbrisson/borneo) support in IntelliJ IDEA — build, run, and test your Java projects without leaving the IDE.

## What is Borneo?

Borneo is a lightweight Java build tool written in Rust, inspired by Cargo. It uses a simple `borneo.kdl` manifest instead of verbose XML or Groovy scripts. This plugin brings full Borneo integration to IntelliJ IDEA.

## What you get

**Just open your project** — the plugin detects `borneo.kdl` automatically and sets everything up: source folders, dependencies, and libraries. No manual configuration needed.

**Run from the gutter** — click the green arrow next to any `main` method to run your app, or use the built-in run configurations for `borneo run`, `borneo build`, and `borneo test`.

**Dependencies just work** — Maven dependencies declared in `borneo.kdl` are resolved and indexed, giving you code completion, navigation, and inspections as you'd expect.

**Live reload** — edit your `borneo.kdl` and the project re-syncs automatically. You can also trigger a manual resync from the right-click menu.

**Kotlin support** — if you have the Kotlin plugin installed, Borneo automatically configures Kotlin facets and libraries for mixed Java/Kotlin projects.

## Getting started

1. Install the [Borneo CLI](https://github.com/saiintbrisson/borneo) (`cargo install borneo`)
2. Install this plugin from the JetBrains Marketplace (or from disk)
3. Open a folder containing a `borneo.kdl` file — the plugin takes care of the rest

## Requirements

- IntelliJ IDEA 2026.1 or later (Community or Ultimate)
- Borneo CLI installed and available on your PATH

## Feedback and issues

Found a bug or have a suggestion? Open an issue on the [GitHub repository](https://github.com/saiintbrisson/borneo-intellij/issues).

## License

See [LICENSE](LICENSE) for details.
