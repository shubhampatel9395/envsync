# Configuration

EnvSync reads saved files at the project root. Use **EnvSync → Create Environment File** to create a base, local or named file. A sanitized .env.example can be a template. It never participates in resolution.

~~~properties
# .env
HOST=localhost
PORT=8080
URL=http://${HOST}:${PORT}
LABEL="sample #1"
~~~

Select **Active Profile** in the project menu or toolbar. **Base only** reads base and local files. **Auto-detect** tries program arguments, the Boot profile field, VM arguments, local and base file hints, launch and inherited environment hints, then Spring configuration files. See [exact hint order and limits](#auto-detect-precedence). A missing named file falls back to base and local. The stored choice can resume when restored.

A matching key wins in this order, highest first:

1. .env.local
2. .env.&lt;selected profile&gt;
3. .env
4. Manual Environment entries in the launch configuration

Within one file the first assignment wins. Interpolation uses merged definitions. A project preview cannot see launch-specific hints. The launch tab offers **Follow Project Profile** and **Fixed Launch Profile**. Select the EnvSync launcher explicitly. Disable injection to return to the native environment. Run again after saving a change. A running process retains its original environment.

In **Environment Manager**, inspect effective and overridden rows. **Edit Source** commits the original expression immediately on OK. Closing a parent dialog does not undo it. In **Properties → EnvSync**, table changes remain pending until **Sync to .env** confirms the destination. Inherited, ambiguous and computed definitions may require source editing. Bulk launch export is unavailable.

Keep credentials out of templates, shared launches, screenshots, shell history and source control. The UI shows full values. Copying a value places it on the system clipboard.

## Auto-detect precedence

EnvSync selects one profile file. The first valid literal hint wins, in this
order. These rules choose EnvSync files and do not rewrite application arguments.

1. Program argument --spring.profiles.active=qa
2. Spring Tools Boot profile field (spring.boot.profile)
3. JVM argument -Dspring.profiles.active=qa
4. SPRING_PROFILES_ACTIVE or spring.profiles.active in .env.local, then .env
5. Manual launch environment SPRING_PROFILES_ACTIVE
6. Inherited SPRING_PROFILES_ACTIVE if the launch appends the native environment
7. spring.profiles.active in application.properties, application.yml or
   application.yaml, searching config/, the project root and src/main/resources/
   in that order, with properties first within each directory
8. Base only

Repeated arguments use the last occurrence within that argument list. For
comma-separated names or a YAML list, EnvSync uses the first name. Supported
YAML is limited to literal dotted keys, nested mappings and simple lists.
Spring expressions, imports and conditional document evaluation are outside
this detector. A project-only preview omits launch-specific sources.
