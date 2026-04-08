This project is an IntelliJ IDEA plugin for **Borneo** (https://github.com/saiintbrisson/borneo), a lightweight Java build tool written in Rust, inspired by Cargo.

**Key Borneo details relevant to the plugin:**
- Manifest file: `borneo.kdl` (KDL format) at project root
- Lockfile: `borneo.lock`
- Manifest nodes: `group`, `artifact`, `version`, `entry`, `source`, `resources`, `dependencies`, `repositories`, `build`, `java`, `test`
- Dependencies use Maven coordinates (`G:A:V`), with scopes: compile, runtime, provided, processor, test
- Source defaults: `src/main/java`, `src/main/resources`
- Commands: `borneo run`, `borneo build`, `borneo test`, `borneo clean`
- Shadow JAR support, JUnit testing, custom javac args
- Borneo CLI is installed via `cargo install`

**Principal feature:** Indexação e code completion no `borneo.kdl` — suporte a nomes de nodes, propriedades, valores válidos e coordenadas Maven em dependências.

Plugin needs KDL parsing, project system integration, run configurations, and possibly Maven coordinate completion.

User writes in Portuguese (pt-BR). Respond in Portuguese when appropriate.
