# Borneo for IntelliJ IDEA

First-class [Borneo](https://github.com/saiintbrisson/borneo) support in IntelliJ IDEA — build, run, and test your Java projects without leaving the IDE.

## What is Borneo?

Borneo is a lightweight Java build tool written in Rust, inspired by Cargo. It uses a simple `borneo.kdl` manifest instead of verbose XML or Groovy scripts. This plugin brings full Borneo integration to IntelliJ IDEA.

## What you get

**Just open your project** — the plugin detects `borneo.kdl` automatically and sets everything up: source folders, dependencies, and libraries. No manual configuration needed.

**Run from the gutter** — click the green arrow next to any `main` method to run your app, or use the built-in run configurations for `borneo run`, `borneo build`, and `borneo test`.


**Dependencies just work** — Maven dependencies declared in `borneo.kdl` are resolved and indexed, giving you code completion, navigation, and inspections as you'd expect.

<img alt="image" src="https://github.com/user-attachments/assets/b5b5c1e7-54bc-4311-bd7f-dfa93e3429ad" />

**Live reload** — edit your `borneo.kdl` and the project re-syncs automatically. You can also trigger a manual resync from the right-click menu.

<img alt="image" src="https://github.com/user-attachments/assets/de2e5ce8-5c12-45fe-8f3e-6ad8a5753f06" />

**Kotlin support** — if you have the Kotlin plugin installed, Borneo automatically configures Kotlin facets and libraries for mixed Java/Kotlin projects.

**Before Sync**

<img alt="image" align="left" src="https://github.com/user-attachments/assets/5f6a03c3-a07e-44a1-abde-dba88027fa4d" />

**After Sync**

<img alt="image" align="right" src="https://github.com/user-attachments/assets/7be64ee5-18e8-4ebb-9d38-8ea8bda74c23" />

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
